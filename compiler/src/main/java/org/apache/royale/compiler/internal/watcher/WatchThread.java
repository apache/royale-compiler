/*
 *
 *  Licensed to the Apache Software Foundation (ASF) under one or more
 *  contributor license agreements.  See the NOTICE file distributed with
 *  this work for additional information regarding copyright ownership.
 *  The ASF licenses this file to You under the Apache License, Version 2.0
 *  (the "License"); you may not use this file except in compliance with
 *  the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 *
 */

package org.apache.royale.compiler.internal.watcher;

import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.royale.compiler.clients.problems.ProblemPrinter;
import org.apache.royale.compiler.clients.problems.ProblemQuery;
import org.apache.royale.compiler.clients.problems.WorkspaceProblemFormatter;
import org.apache.royale.compiler.config.Configuration;
import org.apache.royale.compiler.filespecs.IFileSpecification;
import org.apache.royale.compiler.internal.projects.DependencyGraph;
import org.apache.royale.compiler.internal.projects.RoyaleProject;
import org.apache.royale.compiler.internal.workspaces.Workspace;
import org.apache.royale.compiler.problems.ICompilerProblem;
import org.apache.royale.compiler.problems.InternalCompilerProblem;
import org.apache.royale.compiler.units.ICompilationUnit;
import org.apache.royale.utils.FilenameNormalization;

public class WatchThread extends Thread
{
    /*
     * Exit code enumerations.
     */
    static enum ExitCode
    {
        SUCCESS(0),
        PRINT_HELP(1),
        FAILED_WITH_ERRORS(2),
        FAILED_WITH_EXCEPTIONS(3),
        FAILED_WITH_CONFIG_PROBLEMS(4);

        ExitCode(int code)
        {
            this.code = code;
        }

        final int code;
        
        int getCode()
        {
        	return code;
        }
    }

	/**
	 * Specifies how a target rebuilds and writes compilation units that have
	 * been detected as changed by the watch thread.
	 */
	public static interface IWatchWriter
	{
		/**
		 * Rebuilds the specified compilation units and populates any problems
		 * that were found while rebuilding.
		 */
		void rebuild(Collection<ICompilationUnit> units, Collection<ICompilerProblem> problems) throws InterruptedException, IOException;

		/**
		 * Writes the specified compilation units to the output directory.
		 */
		void write(Collection<ICompilationUnit> units) throws InterruptedException, IOException;

		/**
		 * Removes the output of the specified classes, whose source files were
		 * removed. Called before write(). A writer that writes its whole
		 * output again each time (a SWF or a SWC) has nothing to remove.
		 */
		default void remove(Collection<String> qualifiedNames) throws InterruptedException, IOException
		{
		}
	}

	public WatchThread(String name, IWatchWriter writer, Configuration config, RoyaleProject project, Workspace workspace, ProblemQuery problems)
	{
		super();

		this.name = name;
		this.writer = writer;
		this.config = config;
		this.project = project;
		this.workspace = workspace;
		this.problems = problems;
	}

	private String name;
	private IWatchWriter writer;
	private Configuration config;
	private RoyaleProject project;
	private Workspace workspace;
    private ProblemQuery problems;

	private Map<WatchKey, Path> watchKeys;
	private Set<Path> watchedPaths;
	private WatchService watchService;

	/**
	 * The compilation units of rebuilds that had errors, which wrote nothing:
	 * they're rebuilt and written with the next change. A later rebuild only
	 * covers its own changes and their dependents, so without them a unit
	 * changed while the build was broken (e.g. a class whose change broke a
	 * class that uses it) kept its previous output once the build was fixed.
	 */
	private Set<ICompilationUnit> unwrittenCUs = new HashSet<ICompilationUnit>();

	/**
	 * The classes of source files that were removed, whose output is removed
	 * with the next rebuild that succeeds. Not before: until the classes that
	 * used them are written again, their output still requires them.
	 */
	private Set<String> removedQNames = new HashSet<String>();

	public void run()
	{
		try
		{
			watchKeys = new HashMap<WatchKey, Path>();
			watchService = FileSystems.getDefault().newWatchService();
			watchedPaths = new HashSet<Path>();
			for (String sourcePath : config.getCompilerSourcePath())
			{
				sourcePath = FilenameNormalization.normalize(sourcePath);
				watchPath(Paths.get(sourcePath));
			}
			for (String fileSpec : config.getFileSpecs())
			{
				fileSpec = FilenameNormalization.normalize(fileSpec);
				Path fileSpecPath = Paths.get(fileSpec);
				watchPath(fileSpecPath.getParent());
			}

			System.out.println("Watching for file changes in target " + name + "...");
			while (true)
			{
				if (isInterrupted())
				{
					return;
				}
				checkForChanges();
			}
		}
		catch(Exception e)
		{
			final ICompilerProblem problem = new InternalCompilerProblem(e);
			System.err.println(problem);
			System.exit(ExitCode.FAILED_WITH_EXCEPTIONS.code);
		}
	}

	private void checkForChanges() throws Exception
	{
		// pause the thread while there are no changes pending,
		// for better performance
		WatchKey watchKey = watchService.take();
		
		Set<ICompilationUnit> changedCUs = new HashSet<ICompilationUnit>();
		while (watchKey != null)
		{
			processWatchKey(watchKey, changedCUs);

			// keep handling new changes until we run out
			watchKey = watchService.poll();
		}

		recompile(changedCUs);
	}

	private void processWatchKey(WatchKey watchKey, Set<ICompilationUnit> changedCUs) throws InterruptedException, IOException
	{
		Path path = watchKeys.get(watchKey);
		for (WatchEvent<?> event : watchKey.pollEvents())
		{
			WatchEvent.Kind<?> kind = event.kind();
			Path childPath = (Path) event.context();
			childPath = path.resolve(childPath);
			if (kind.equals(StandardWatchEventKinds.ENTRY_CREATE) && Files.isDirectory(childPath))
			{
				addDirectory(childPath, changedCUs);
				continue;
			}
			String fileName = childPath.getFileName().toString();
			if (fileName.endsWith(".mxml") || fileName.endsWith(".as"))
			{
				String normalizedChildPath = FilenameNormalization.normalize(childPath.toString());
				IFileSpecification fileSpec = workspace.getFileSpecification(normalizedChildPath);

				// before the workspace invalidates them, while the dependency
				// graph still has their edges
				addInvalidatedDependents(normalizedChildPath, changedCUs);

				if (kind.equals(StandardWatchEventKinds.ENTRY_CREATE))
				{
					// editors (and tools like sed -i) that save by renaming a
					// temporary file over the original report a create, not a
					// modify. fileAdded() doesn't invalidate the compilation
					// units of a file that the workspace already knows, so the
					// previous content would be compiled again.
					if (workspace.getCompilationUnits(normalizedChildPath, project).isEmpty())
					{
						workspace.fileAdded(fileSpec);
					}
					else
					{
						workspace.fileChanged(fileSpec);
					}
				}
				else if (kind.equals(StandardWatchEventKinds.ENTRY_DELETE))
				{
					// while the workspace still knows the file's units
					for (ICompilationUnit cu : workspace.getCompilationUnits(normalizedChildPath, project))
					{
						removedQNames.addAll(cu.getQualifiedNames());
					}
					workspace.fileRemoved(fileSpec);
				}
				else if (kind.equals(StandardWatchEventKinds.ENTRY_MODIFY))
				{
					workspace.fileChanged(fileSpec);
				}
				for (ICompilationUnit cu : workspace.getCompilationUnits(normalizedChildPath, project))
				{
					changedCUs.add(cu);
				}
			}
		}
		if (!watchKey.reset())
		{
			watchKeys.remove(watchKey);
		}
	}

	private void recompile(Set<ICompilationUnit> changedCUs) throws InterruptedException, IOException
	{
		if (changedCUs.size() == 0 && removedQNames.size() == 0)
		{
		    return;
		}

		System.out.println("File change detected. Recompiling " + name + "...");

		addUnwritten(changedCUs);

		problems.clear();

		// An unexpected failure in one recompile (e.g. while publishing) used to end the watch
		// (run() exits the VM on any exception), so every later change went unnoticed until
		// it was restarted by hand. Report it and keep watching: the next change recompiles.
		try
		{
			writer.rebuild(changedCUs, problems.getProblems());

			List<ICompilerProblem> errs = new ArrayList<ICompilerProblem>();
			List<ICompilerProblem> warns = new ArrayList<ICompilerProblem>();
			problems.getErrorsAndWarnings(errs, warns);

			if (!problems.hasFilteredProblems() || !problems.hasErrors())
			{
				removeOutputOfRemovedFiles();
				writer.write(changedCUs);
				unwrittenCUs.clear();
			}
			else
			{
				unwrittenCUs.addAll(changedCUs);
			}
		}
		catch (InterruptedException e)
		{
			throw e;
		}
		catch (Exception e)
		{
			unwrittenCUs.addAll(changedCUs);
			System.err.println(new InternalCompilerProblem(e));
			System.err.println("Recompiling " + name + " failed. Still watching: save a file to recompile again.");
		}

		if (problems.hasFilteredProblems())
		{
			Iterable<ICompilerProblem> filteredProblems = problems.getFilteredProblems();
			final WorkspaceProblemFormatter formatter = new WorkspaceProblemFormatter(
					workspace);
			final ProblemPrinter printer = new ProblemPrinter(formatter);
			printer.printProblems(filteredProblems);
		}

		System.out.println("Watching for file changes in target " + name + "...");
	}

	/**
	 * Removes the output of the classes whose source files were removed (see
	 * removedQNames), except a class that's in the build again: a file that
	 * was saved by deleting and creating it again, or a class that moved to
	 * another file.
	 */
	private void removeOutputOfRemovedFiles() throws InterruptedException, IOException
	{
		List<String> qnames = new ArrayList<String>();
		for (String qname : removedQNames)
		{
			if (project.resolveQNameToCompilationUnit(qname) == null)
			{
				qnames.add(qname);
			}
		}
		removedQNames.clear();

		if (!qnames.isEmpty())
		{
			writer.remove(qnames);
		}
	}

	/**
	 * Adds the units that earlier rebuilds couldn't write (see unwrittenCUs),
	 * except those whose file has been removed since.
	 */
	private void addUnwritten(Set<ICompilationUnit> changedCUs)
	{
		for (ICompilationUnit cu : unwrittenCUs)
		{
			String path = cu.getAbsoluteFilename();
			if (path != null && workspace.getCompilationUnits(path, project).contains(cu))
			{
				changedCUs.add(cu);
			}
		}
	}

	/**
	 * Adds the compilation units that a change to the file invalidates: the
	 * same set that the workspace cleans (see Workspace.invalidate()), which is
	 * the units that depend on the file's units, and through inheritance,
	 * signature and namespace dependencies, their dependents too. It's computed
	 * before the file's units are invalidated, because the cleaned units only
	 * get their dependency edges back once they're built again, so after the
	 * rebuild they couldn't be found from the changed units anymore.
	 */
	private void addInvalidatedDependents(String normalizedPath, Set<ICompilationUnit> changedCUs)
	{
		Collection<ICompilationUnit> units = workspace.getCompilationUnits(normalizedPath, project);
		if (units.isEmpty())
		{
			return;
		}
		Set<ICompilationUnit> dependents = DependencyGraph.computeInvalidationSet(units);
		// the file's own units are added after the workspace is notified,
		// unless the file was removed
		dependents.removeAll(units);
		changedCUs.addAll(dependents);
	}

	/**
	 * A directory created (or moved in) after the watch started: watch it too,
	 * and add the files that it already has, which were created before it was
	 * watched and so have no events of their own.
	 */
	private void addDirectory(Path directoryPath, final Set<ICompilationUnit> changedCUs) throws IOException
	{
		watchPath(directoryPath);
		java.nio.file.Files.walkFileTree(directoryPath, new SimpleFileVisitor<Path>() {
			@Override
			public FileVisitResult visitFile(Path filePath, BasicFileAttributes attrs)
					throws IOException {
				String fileName = filePath.getFileName().toString();
				if (fileName.endsWith(".mxml") || fileName.endsWith(".as"))
				{
					String normalizedFilePath = FilenameNormalization.normalize(filePath.toString());
					if (workspace.getCompilationUnits(normalizedFilePath, project).isEmpty())
					{
						workspace.fileAdded(workspace.getFileSpecification(normalizedFilePath));
					}
					changedCUs.addAll(workspace.getCompilationUnits(normalizedFilePath, project));
				}
				return FileVisitResult.CONTINUE;
			}
		});
	}

    private void watchPath(Path path) throws IOException
    {
        path = path.toAbsolutePath();
        if (watchedPaths.contains(path))
        {
            return;
        }
        watchedPaths.add(path);
		java.nio.file.Files.walkFileTree(path, new SimpleFileVisitor<Path>() {
			@Override
			public FileVisitResult preVisitDirectory(Path subPath, BasicFileAttributes attrs)
					throws IOException {
				WatchKey watchKey = subPath.register(watchService, StandardWatchEventKinds.ENTRY_CREATE,
						StandardWatchEventKinds.ENTRY_DELETE, StandardWatchEventKinds.ENTRY_MODIFY);
				watchKeys.put(watchKey, subPath);
				return FileVisitResult.CONTINUE;
			}
		});
    }
}
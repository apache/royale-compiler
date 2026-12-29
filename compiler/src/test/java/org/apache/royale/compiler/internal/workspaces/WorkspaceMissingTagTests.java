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
package org.apache.royale.compiler.internal.workspaces;

import static org.hamcrest.core.Is.is;
import static org.junit.Assert.assertThat;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;

import org.apache.royale.compiler.filespecs.FileSpecification;
import org.apache.royale.compiler.internal.projects.RoyaleProject;
import org.apache.royale.compiler.internal.projects.RoyaleProjectConfigurator;
import org.apache.royale.compiler.problems.ICompilerProblem;
import org.apache.royale.compiler.problems.MXMLUnresolvedTagProblem;
import org.apache.royale.compiler.units.ICompilationUnit;
import org.apache.royale.utils.FilenameNormalization;
import org.apache.royale.utils.ITestAdapter;
import org.apache.royale.utils.TestAdapterFactory;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * JUnit tests for MXML tags whose class is missing, and is added to the
 * {@link Workspace} later.
 */
public class WorkspaceMissingTagTests
{
	private static final String COMPONENT = "package components { public class Component { } }";

	@Rule
	public TemporaryFolder folder = new TemporaryFolder();

	private Workspace workspace;
	private RoyaleProject project;
	private File componentFile;
	private File mxmlFile;

	@Before
	public void setUp() throws IOException
	{
		File sourceFolder = FilenameNormalization.normalize(folder.getRoot());
		componentFile = new File(sourceFolder, "components/Component.as");
		componentFile.getParentFile().mkdir();
		mxmlFile = new File(sourceFolder, "Main.mxml");
		write(mxmlFile, "<root:Object xmlns:fx=\"http://ns.adobe.com/mxml/2009\" xmlns:root=\"*\" xmlns:components=\"components.*\">"
				+ "<fx:Declarations><components:Component/></fx:Declarations></root:Object>");

		workspace = new Workspace();
		project = new RoyaleProject(workspace);
		RoyaleProjectConfigurator.configure(project);

		ITestAdapter testAdapter = TestAdapterFactory.getTestAdapter();
		List<File> libraries = testAdapter.getLibraries(false);
		libraries.add(new File(FilenameNormalization.normalize("../compiler-externc/target/js.swc")));
		project.setLibraries(libraries);
	}

	private void write(File file, String text) throws IOException
	{
		Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
	}

	private void setSourcePath()
	{
		project.setSourcePath(Collections.singletonList(mxmlFile.getParentFile()));
	}

	private int countUnresolvedTags() throws InterruptedException
	{
		ICompilationUnit unit = workspace.getCompilationUnits(mxmlFile.getPath(), project).iterator().next();
		// the compilation unit's dependencies are known once these are done
		unit.getOutgoingDependenciesRequest().get();
		int count = 0;
		for (ICompilerProblem problem : unit.getSyntaxTreeRequest().get().getProblems())
		{
			if (problem instanceof MXMLUnresolvedTagProblem)
			{
				count++;
			}
		}
		return count;
	}

	@Test
	public void fileAdded_componentOfTag() throws Exception
	{
		setSourcePath();
		assertThat("unresolved tags before", countUnresolvedTags(), is(1));

		write(componentFile, COMPONENT);
		workspace.fileAdded(new FileSpecification(componentFile.getPath()));

		assertThat("unresolved tags after", countUnresolvedTags(), is(0));
	}

	/**
	 * The MXML file changes while its component is missing, such as when a tool
	 * replaces several files at once.
	 */
	@Test
	public void fileRemovedAndAddedAgain_componentOfTag() throws Exception
	{
		write(componentFile, COMPONENT);
		setSourcePath();
		assertThat("unresolved tags before", countUnresolvedTags(), is(0));

		Files.delete(componentFile.toPath());
		workspace.fileRemoved(new FileSpecification(componentFile.getPath()));
		workspace.fileChanged(new FileSpecification(mxmlFile.getPath()));
		assertThat("unresolved tags while removed", countUnresolvedTags(), is(1));

		write(componentFile, COMPONENT);
		workspace.fileAdded(new FileSpecification(componentFile.getPath()));

		assertThat("unresolved tags after", countUnresolvedTags(), is(0));
	}
}

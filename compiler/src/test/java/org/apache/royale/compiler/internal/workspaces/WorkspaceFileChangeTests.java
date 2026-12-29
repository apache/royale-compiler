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
import java.nio.file.StandardCopyOption;
import java.util.Collections;
import java.util.List;

import org.apache.royale.compiler.filespecs.FileSpecification;
import org.apache.royale.compiler.internal.projects.RoyaleProject;
import org.apache.royale.compiler.internal.projects.RoyaleProjectConfigurator;
import org.apache.royale.compiler.units.ICompilationUnit;
import org.apache.royale.utils.FilenameNormalization;
import org.apache.royale.utils.ITestAdapter;
import org.apache.royale.utils.TestAdapterFactory;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/**
 * JUnit tests for how {@link Workspace} updates its compilation units when it's
 * notified of a change to a file.
 */
public class WorkspaceFileChangeTests
{
	@Rule
	public TemporaryFolder folder = new TemporaryFolder();

	private Workspace workspace;
	private RoyaleProject project;
	private File declaringFile;
	private File callingFile;

	@Before
	public void setUp() throws IOException
	{
		File sourceFolder = FilenameNormalization.normalize(folder.getRoot());
		declaringFile = new File(sourceFolder, "Declaring.as");
		callingFile = new File(sourceFolder, "Calling.as");
		write(declaringFile, "package { public class Declaring { public function run():void {} } }");
		write(callingFile, "package { public class Calling { public function Calling() { new Declaring().run(); } } }");

		workspace = new Workspace();
		project = new RoyaleProject(workspace);
		RoyaleProjectConfigurator.configure(project);

		ITestAdapter testAdapter = TestAdapterFactory.getTestAdapter();
		List<File> libraries = testAdapter.getLibraries(false);
		libraries.add(new File(FilenameNormalization.normalize("../compiler-externc/target/js.swc")));
		project.setLibraries(libraries);
		project.setSourcePath(Collections.singletonList(sourceFolder));
	}

	private void write(File file, String text) throws IOException
	{
		Files.write(file.toPath(), text.getBytes(StandardCharsets.UTF_8));
	}

	private int countCallingProblems() throws InterruptedException
	{
		ICompilationUnit unit = workspace.getCompilationUnits(callingFile.getPath(), project).iterator().next();
		return unit.getABCBytesRequest().get().getProblems().length;
	}

	@Test
	public void fileChanged_methodRenamed() throws Exception
	{
		assertThat("problems before", countCallingProblems(), is(0));

		write(declaringFile, "package { public class Declaring { public function click():void {} } }");
		workspace.fileChanged(new FileSpecification(declaringFile.getPath()));

		assertThat("problems after", countCallingProblems(), is(1));
	}

	/**
	 * Some tools save a file by moving a new file over the original, and file
	 * watchers may report that as an added file.
	 */
	@Test
	public void fileAdded_knownFileReplaced() throws Exception
	{
		assertThat("problems before", countCallingProblems(), is(0));

		File newFile = folder.newFile("replacement.tmp");
		write(newFile, "package { public class Declaring { public function click():void {} } }");
		Files.move(newFile.toPath(), declaringFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
		workspace.fileAdded(new FileSpecification(declaringFile.getPath()));

		assertThat("problems after", countCallingProblems(), is(1));
	}

	@Test
	public void fileAdded_missingFile() throws Exception
	{
		write(callingFile, "package { public class Calling { public function Calling() { new Added().run(); } } }");
		workspace.fileChanged(new FileSpecification(callingFile.getPath()));
		assertThat("problems before", countCallingProblems() > 0, is(true));

		File addedFile = new File(callingFile.getParentFile(), "Added.as");
		write(addedFile, "package { public class Added { public function run():void {} } }");
		workspace.fileAdded(new FileSpecification(addedFile.getPath()));

		assertThat("problems after", countCallingProblems(), is(0));
	}
}

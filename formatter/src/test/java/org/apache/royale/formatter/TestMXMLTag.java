////////////////////////////////////////////////////////////////////////////////
//
//  Licensed to the Apache Software Foundation (ASF) under one or more
//  contributor license agreements.  See the NOTICE file distributed with
//  this work for additional information regarding copyright ownership.
//  The ASF licenses this file to You under the Apache License, Version 2.0
//  (the "License"); you may not use this file except in compliance with
//  the License.  You may obtain a copy of the License at
//
//      http://www.apache.org/licenses/LICENSE-2.0
//
//  Unless required by applicable law or agreed to in writing, software
//  distributed under the License is distributed on an "AS IS" BASIS,
//  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
//  See the License for the specific language governing permissions and
//  limitations under the License.
//
////////////////////////////////////////////////////////////////////////////////

package org.apache.royale.formatter;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.apache.royale.formatter.config.FirstAttributeNewLine;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public class TestMXMLTag extends BaseFormatterTests {
	@Rule
	public TemporaryFolder temporaryFolder = new TemporaryFolder();

	@Test
	public void testSelfClosingTag() {
		FormatterSettings settings = new FormatterSettings();
		settings.insertSpaces = false;
		MXMLTokenFormatter formatter = new MXMLTokenFormatter(settings);
		String result = formatter.format("file.mxml",
		// @formatter:off
			"<s:Tag />",
			// @formatter:on
			problems
		);
		assertEquals(
		// @formatter:off
				"<s:Tag/>",
				// @formatter:on
				result);
	}

	@Test
	public void testTagWithEmptyText() {
		FormatterSettings settings = new FormatterSettings();
		settings.insertSpaces = false;
		MXMLTokenFormatter formatter = new MXMLTokenFormatter(settings);
		String result = formatter.format("file.mxml",
		// @formatter:off
			"<s:Tag></s:Tag>",
			// @formatter:on
			problems
		);
		assertEquals(
		// @formatter:off
				"<s:Tag></s:Tag>",
				// @formatter:on
				result);
	}

	@Test
	public void testTagWithText() {
		FormatterSettings settings = new FormatterSettings();
		settings.insertSpaces = false;
		MXMLTokenFormatter formatter = new MXMLTokenFormatter(settings);
		String result = formatter.format("file.mxml",
		// @formatter:off
			"<s:Tag>Hello World</s:Tag>",
			// @formatter:on
			problems
		);
		assertEquals(
		// @formatter:off
				"<s:Tag>Hello World</s:Tag>",
				// @formatter:on
				result);
	}

	@Test
	public void testTagWithTextAndNewLines() {
		FormatterSettings settings = new FormatterSettings();
		settings.insertSpaces = false;
		MXMLTokenFormatter formatter = new MXMLTokenFormatter(settings);
		String result = formatter.format("file.mxml",
		// @formatter:off
			"<s:Tag>\n" +
			"\tHello World\n" +
			"</s:Tag>",
			// @formatter:on
			problems
		);
		assertEquals(
		// @formatter:off
				"<s:Tag>\n" +
				"\tHello World\n" +
				"</s:Tag>",
				// @formatter:on
				result);
	}

	@Test
	public void testTagWithNewLineText() {
		FormatterSettings settings = new FormatterSettings();
		settings.insertSpaces = false;
		MXMLTokenFormatter formatter = new MXMLTokenFormatter(settings);
		String result = formatter.format("file.mxml",
		// @formatter:off
			"<s:Tag>\n" +
			"</s:Tag>",
			// @formatter:on
			problems
		);
		assertEquals(
		// @formatter:off
				"<s:Tag>\n" +
				"</s:Tag>",
				// @formatter:on
				result);
	}

	@Test
	public void testNewLinesBetweenTags() {
		FormatterSettings settings = new FormatterSettings();
		settings.insertSpaces = false;
		MXMLTokenFormatter formatter = new MXMLTokenFormatter(settings);
		String result = formatter.format("file.mxml",
		// @formatter:off
			"<s:Tag>\n" +
			"\n" +
			"</s:Tag>\n" +
			"\n" +
			"<s:Tag/>",
			// @formatter:on
			problems
		);
		assertEquals(
		// @formatter:off
				"<s:Tag>\n" +
				"\n" +
				"</s:Tag>\n" +
				"\n" +
				"<s:Tag/>",
				// @formatter:on
				result);
	}

	@Test
	public void testExcessWhitespaceBetweenTags() {
		FormatterSettings settings = new FormatterSettings();
		settings.insertSpaces = false;
		MXMLTokenFormatter formatter = new MXMLTokenFormatter(settings);
		String result = formatter.format("file.mxml",
		// @formatter:off
			"<s:Tag>\t\n" +
			"\n\t" +
			"\t</s:Tag>",
			// @formatter:on
			problems
		);
		assertEquals(
		// @formatter:off
				"<s:Tag>\n" +
				"\n" +
				"</s:Tag>",
				// @formatter:on
				result);
	}

	@Test
	public void testMixedTextAndTagChildren1() {
		FormatterSettings settings = new FormatterSettings();
		settings.insertSpaces = false;
		MXMLTokenFormatter formatter = new MXMLTokenFormatter(settings);
		String result = formatter.format("file.mxml",
		// @formatter:off
			"<s:Tag>text <s:Tag/></s:Tag>",
			// @formatter:on
			problems
		);
		assertEquals(
		// @formatter:off
				"<s:Tag>text <s:Tag/></s:Tag>",
				// @formatter:on
				result);
	}

	@Test
	public void testMixedTextAndTagChildren2() {
		FormatterSettings settings = new FormatterSettings();
		settings.insertSpaces = false;
		MXMLTokenFormatter formatter = new MXMLTokenFormatter(settings);
		String result = formatter.format("file.mxml",
		// @formatter:off
			"<s:Tag><s:Tag/> text</s:Tag>",
			// @formatter:on
			problems
		);
		assertEquals(
		// @formatter:off
				"<s:Tag><s:Tag/> text</s:Tag>",
				// @formatter:on
				result);
	}

	@Test
	public void testMixedTextAndTagChildren3() {
		FormatterSettings settings = new FormatterSettings();
		settings.insertSpaces = false;
		MXMLTokenFormatter formatter = new MXMLTokenFormatter(settings);
		String result = formatter.format("file.mxml",
		// @formatter:off
			"<s:Tag><s:Tag/> text <s:Tag/></s:Tag>",
			// @formatter:on
			problems
		);
		assertEquals(
		// @formatter:off
				"<s:Tag><s:Tag/> text <s:Tag/></s:Tag>",
				// @formatter:on
				result);
	}

	@Test
	public void testMultipleAttributes() {
		FormatterSettings settings = new FormatterSettings();
		settings.insertSpaces = false;
		settings.mxmlInsertNewLineBetweenAttributes = false;
		settings.mxmlAlignAttributes = false;
		MXMLTokenFormatter formatter = new MXMLTokenFormatter(settings);
		String result = formatter.format("file.mxml",
		// @formatter:off
			"<s:Tag one=\"1\"   two=\"2\"/>",
			// @formatter:on
			problems
		);
		assertEquals(
		// @formatter:off
				"<s:Tag one=\"1\" two=\"2\"/>",
				// @formatter:on
				result);
	}

	@Test
	public void testMultipleAttributesOnePerLine() {
		FormatterSettings settings = new FormatterSettings();
		settings.insertSpaces = false;
		settings.mxmlInsertNewLineBetweenAttributes = true;
		settings.mxmlAlignAttributes = false;
		MXMLTokenFormatter formatter = new MXMLTokenFormatter(settings);
		String result = formatter.format("file.mxml",
		// @formatter:off
			"<s:Tag one=\"1\" two=\"2\"/>",
			// @formatter:on
			problems
		);
		assertEquals(
		// @formatter:off
				"<s:Tag one=\"1\"\n" +
				"\ttwo=\"2\"/>",
				// @formatter:on
				result);
	}

	@Test
	public void testFirstAttributeModesWithInlineMultipleAttributes() {
		String input = "<s:Tag one=\"1\" two=\"2\"/>";
		String wrapped = "<s:Tag\n\tone=\"1\" two=\"2\"/>";
		assertFirstAttributeMode(FirstAttributeNewLine.NEVER, false, input, input);
		assertFirstAttributeMode(FirstAttributeNewLine.ALWAYS, false, input, wrapped);
		assertFirstAttributeMode(FirstAttributeNewLine.IF_MULTIPLE, false, input, wrapped);
	}

	@Test
	public void testFirstAttributeModesWithOneAttribute() {
		String input = "<s:Tag one=\"1\"/>";
		assertFirstAttributeMode(FirstAttributeNewLine.NEVER, true, input, input);
		assertFirstAttributeMode(FirstAttributeNewLine.IF_MULTIPLE, true, input, input);
		assertFirstAttributeMode(FirstAttributeNewLine.ALWAYS, true, input, "<s:Tag\n\tone=\"1\"/>");
		assertFirstAttributeMode(FirstAttributeNewLine.ALWAYS, false, input, "<s:Tag\n\tone=\"1\"/>");
	}

	@Test
	public void testFirstAttributeModeWithNoAttributes() {
		String input = "<s:Tag/>";
		assertFirstAttributeMode(FirstAttributeNewLine.ALWAYS, false, input, input);
		assertFirstAttributeMode(FirstAttributeNewLine.IF_MULTIPLE, false, input, input);
	}

	@Test
	public void testFirstAttributeModeWithOneAttributePerLine() {
		assertFirstAttributeMode(FirstAttributeNewLine.IF_MULTIPLE, true,
				"<s:Tag one=\"1\" two=\"2\"/>",
				"<s:Tag\n\tone=\"1\"\n\ttwo=\"2\"/>");
	}

	@Test
	public void testFirstAttributeModeWithMultilineAttributeValue() {
		String input = "<s:Tag one=\"first\nsecond\"\n\ttwo=\"2\"/>";
		assertFirstAttributeMode(FirstAttributeNewLine.IF_MULTIPLE, false, input,
				"<s:Tag\n\tone=\"first\nsecond\"\n\ttwo=\"2\"/>");
	}

	@Test
	public void testFirstAttributeModeCommandLine() throws IOException {
		File file = temporaryFolder.newFile("input.mxml");
		String input = "<s:Tag one=\"1\" two=\"2\"/>";
		Files.write(file.toPath(), input.getBytes(StandardCharsets.UTF_8));
		assertEquals(0, new FORMATTER().execute(new String[] {
				"-write-files=true", "-mxml-insert-new-line-attributes=false", file.getAbsolutePath()
		}));
		assertEquals(input, new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
		assertEquals(0, new FORMATTER().execute(new String[] {
				"-write-files=true", "-mxml-insert-new-line-attributes=false",
				"-mxml-insert-new-line-first-attribute=if-multiple", file.getAbsolutePath()
		}));
		assertEquals("<s:Tag\n\tone=\"1\" two=\"2\"/>",
				new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
	}

	@Test
	public void testFirstAttributeModeRejectsInvalidCommandLineValue() throws IOException {
		File file = temporaryFolder.newFile("invalid-mode.mxml");
		String input = "<s:Tag one=\"1\"/>";
		Files.write(file.toPath(), input.getBytes(StandardCharsets.UTF_8));
		int exitCode = new FORMATTER().execute(new String[] {
				"-write-files=true", "-mxml-insert-new-line-first-attribute=invalid", file.getAbsolutePath()
		});
		assertNotEquals(0, exitCode);
		assertEquals(input, new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
	}

	private void assertFirstAttributeMode(FirstAttributeNewLine mode, boolean betweenAttributes, String input,
			String expected) {
		FormatterSettings settings = new FormatterSettings();
		settings.insertSpaces = false;
		settings.mxmlInsertNewLineBetweenAttributes = betweenAttributes;
		settings.mxmlInsertNewLineBeforeFirstAttribute = mode;
		MXMLTokenFormatter formatter = new MXMLTokenFormatter(settings);
		String result = formatter.format("file.mxml", input, problems);
		assertEquals(expected, result);
		assertEquals(expected, formatter.format("file.mxml", result, problems));
	}

	@Test
	public void testMXMLAlignAttributes() {
		FormatterSettings settings = new FormatterSettings();
		settings.insertSpaces = false;
		settings.mxmlInsertNewLineBetweenAttributes = true;
		settings.mxmlAlignAttributes = true;
		MXMLTokenFormatter formatter = new MXMLTokenFormatter(settings);
		String result = formatter.format("file.mxml",
		// @formatter:off
			"<s:Tag one=\"1\" two=\"2\" three=\"3\"/>",
			// @formatter:on
			problems
		);
		assertEquals(
		// @formatter:off
				"<s:Tag one=\"1\"\n" +
				"\t   two=\"2\"\n" +
				"\t   three=\"3\"/>",
				// @formatter:on
				result);
	}
}
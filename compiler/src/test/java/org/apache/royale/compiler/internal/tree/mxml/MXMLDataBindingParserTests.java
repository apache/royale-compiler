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
package org.apache.royale.compiler.internal.tree.mxml;

import static org.hamcrest.core.Is.is;
import static org.junit.Assert.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.apache.royale.compiler.tree.as.IASNode;
import org.apache.royale.compiler.tree.as.IIdentifierNode;
import org.apache.royale.compiler.tree.as.ILiteralNode;
import org.apache.royale.compiler.tree.mxml.IMXMLConcatenatedDataBindingNode;
import org.apache.royale.compiler.tree.mxml.IMXMLFileNode;
import org.apache.royale.compiler.tree.mxml.IMXMLPropertySpecifierNode;
import org.apache.royale.compiler.tree.mxml.IMXMLSingleDataBindingNode;
import org.junit.Test;

/**
 * JUnit tests for the locations of the identifiers in databindings, especially
 * the ones that come after entities.
 */
public class MXMLDataBindingParserTests extends MXMLPropertySpecifierNodeTests
{
	@Override
	protected String getPropertyType()
	{
		return "Object";
	}

	/**
	 * Checks that each identifier's offsets, lines, and columns contain its name.
	 */
	private void testIdentifiers(String[] code, String... names)
	{
		String mxml = getMXML(code);
		IMXMLFileNode fileNode = getMXMLFileNode(mxml);
		IASNode propertyNode = findFirstDescendantOfType(fileNode, IMXMLPropertySpecifierNode.class);

		List<IIdentifierNode> identifiers = new ArrayList<IIdentifierNode>();
		findIdentifiers(propertyNode, identifiers);
		assertThat("identifier count", identifiers.size(), is(names.length));

		String[] lines = mxml.split("\n", -1);
		for (int i = 0; i < names.length; i++)
		{
			IIdentifierNode identifier = identifiers.get(i);
			assertThat("getName", identifier.getName(), is(names[i]));
			assertThat("offsets of " + names[i],
				mxml.substring(identifier.getAbsoluteStart(), identifier.getAbsoluteEnd()), is(names[i]));
			assertThat("lines of " + names[i], identifier.getEndLine(), is(identifier.getLine()));
			assertThat("columns of " + names[i],
				lines[identifier.getLine()].substring(identifier.getColumn(), identifier.getEndColumn()), is(names[i]));
		}
	}

	private void findIdentifiers(IASNode node, List<IIdentifierNode> identifiers)
	{
		if (node instanceof IIdentifierNode)
			identifiers.add((IIdentifierNode)node);

		for (int i = 0; i < node.getChildCount(); i++)
			findIdentifiers(node.getChild(i), identifiers);
	}

	@Test
	public void attribute_noEntity()
	{
		testIdentifiers(new String[] { "<MyComp p='{a1 || b1}'/>" }, "a1", "b1");
	}

	@Test
	public void attribute_afterEntities()
	{
		testIdentifiers(new String[] { "<MyComp p='{a1 &amp;&amp; b1 &amp;&amp; a1}'/>" }, "a1", "b1", "a1");
	}

	@Test
	public void attribute_otherEntities()
	{
		testIdentifiers(new String[] { "<MyComp p='{a1 &lt; b1 ? c1 : d1}'/>" }, "a1", "b1", "c1", "d1");
		testIdentifiers(new String[] { "<MyComp p='{a1 &gt; b1 ? c1 : d1}'/>" }, "a1", "b1", "c1", "d1");
		testIdentifiers(new String[] { "<MyComp p='{a1 + &quot;x&quot; + b1}'/>" }, "a1", "b1");
		testIdentifiers(new String[] { "<MyComp p='{a1 &#38;&#x26; b1}'/>" }, "a1", "b1");
	}

	@Test
	public void attribute_entityOutsideDatabinding()
	{
		testIdentifiers(new String[] { "<MyComp p='R &amp; D {a1} &amp; {b1}'/>" }, "a1", "b1");
	}

	@Test
	public void attribute_lineBreaks()
	{
		testIdentifiers(new String[] { "<MyComp p='{a1 ||", "  b1 || c1}'/>" }, "a1", "b1", "c1");
		testIdentifiers(new String[] { "<MyComp p='{a1 &amp;&amp;", "  b1 &amp;&amp; c1}'/>" }, "a1", "b1", "c1");
		testIdentifiers(new String[] { "<MyComp p='x", " &amp; {a1 &amp;&amp; b1}'/>" }, "a1", "b1");
	}

	@Test
	public void text_afterEntities()
	{
		testIdentifiers(new String[] { "<MyComp><p>{a1 &amp;&amp; b1}</p></MyComp>" }, "a1", "b1");
		testIdentifiers(new String[] { "<MyComp><p>{a1 &amp;&amp;", "  b1 &lt; c1}</p></MyComp>" }, "a1", "b1", "c1");
	}

	@Test
	public void attribute_concatenation()
	{
		IMXMLPropertySpecifierNode node =
			getMXMLPropertySpecifierNode(new String[] { "<MyComp p='R &amp; D {a1 &amp;&amp; b1} &lt; {c1}'/>" });
		IMXMLConcatenatedDataBindingNode concatenated =
			(IMXMLConcatenatedDataBindingNode)findFirstDescendantOfType(node, IMXMLConcatenatedDataBindingNode.class);
		assertThat("getChildCount", concatenated.getChildCount(), is(4));
		assertThat("child 0", ((ILiteralNode)concatenated.getChild(0)).getValue(), is("R & D "));
		assertThat("child 1", concatenated.getChild(1) instanceof IMXMLSingleDataBindingNode, is(true));
		assertThat("child 2", ((ILiteralNode)concatenated.getChild(2)).getValue(), is(" < "));
		assertThat("child 3", concatenated.getChild(3) instanceof IMXMLSingleDataBindingNode, is(true));
	}
}

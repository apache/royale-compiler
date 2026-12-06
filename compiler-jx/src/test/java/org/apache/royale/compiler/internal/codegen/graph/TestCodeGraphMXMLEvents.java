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

package org.apache.royale.compiler.internal.codegen.graph;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.Collections;
import java.util.List;

import org.apache.royale.compiler.definitions.IDefinition;
import org.apache.royale.compiler.internal.test.MXMLTestBase;
import org.apache.royale.compiler.tree.as.IASNode;
import org.apache.royale.compiler.tree.mxml.IMXMLFileNode;
import org.junit.Test;

public class TestCodeGraphMXMLEvents extends MXMLTestBase
{
    @Test
    public void testMXMLEventAttributesAndScriptEventsAreCollected()
    {
        IMXMLFileNode fileNode = compileMXML(""
                + "<custom:TestInstance xmlns:fx=\"http://ns.adobe.com/mxml/2009\""
                + " xmlns:custom=\"library://ns.apache.org/royale/test\""
                + " complete=\"completeHandler(event)\">\n"
                + "<fx:Script><![CDATA[\n"
                + "private function completeHandler(event:Object):void {\n"
                + "    dispatchEvent(\"done\");\n"
                + "}\n"
                + "public function dispatchEvent(event:Object):Boolean { return true; }\n"
                + "]]></fx:Script>\n"
                + "<custom:Button complete=\"someFunction()\"/>\n"
                + "</custom:TestInstance>");
        IDefinition document = fileNode.getDocumentNode().getClassDefinition();

        CodeGraphModel model = new CodeGraphExporter(project).export(Collections.singleton(document),
                Collections.<IASNode>singletonList(fileNode), "js", null);
        List<CodeGraphEvent> events = model.getSymbols().get(0).getEvents();

        assertEquals(3, events.size());
        CodeGraphEvent rootListen = findEvent(events, "listen", "completeHandler");
        assertEquals("mxml", rootListen.getVia());
        assertEquals("complete", rootListen.getName());
        assertEquals("custom.TestEvent", rootListen.getEventClass().getQualifiedName());
        assertEquals(document.getQualifiedName(), rootListen.getTarget().getQualifiedName());
        assertNull(rootListen.getMember());
        assertEquals(1, rootListen.getLine());

        CodeGraphEvent buttonListen = findEvent(events, "listen", "someFunction");
        assertEquals("custom.Button", buttonListen.getTarget().getQualifiedName());
        assertEquals(8, buttonListen.getLine());

        CodeGraphEvent dispatch = findEvent(events, "dispatch", null);
        assertEquals("done", dispatch.getName());
        assertEquals("completeHandler", dispatch.getMember());
    }

    @Test
    public void testEventsInsideInlineComponentsAreNotAttributedToTheDocument()
    {
        IMXMLFileNode fileNode = compileMXML(""
                + "<custom:TestInstance xmlns:fx=\"http://ns.adobe.com/mxml/2009\""
                + " xmlns:custom=\"library://ns.apache.org/royale/test\">\n"
                + "<fx:Declarations>\n"
                + "<fx:Component className=\"InlineRenderer\">\n"
                + "<custom:TestInstance complete=\"someFunction()\">\n"
                + "<fx:Script><![CDATA[\n"
                + "public function commit():void { dispatchEvent(\"inner\"); }\n"
                + "public function dispatchEvent(event:Object):Boolean { return true; }\n"
                + "]]></fx:Script>\n"
                + "</custom:TestInstance>\n"
                + "</fx:Component>\n"
                + "</fx:Declarations>\n"
                + "</custom:TestInstance>");
        IDefinition document = fileNode.getDocumentNode().getClassDefinition();

        CodeGraphModel model = new CodeGraphExporter(project).export(Collections.singleton(document),
                Collections.<IASNode>singletonList(fileNode), "js", null);

        assertEquals(0, model.getSymbols().get(0).getEvents().size());
    }

    private CodeGraphEvent findEvent(List<CodeGraphEvent> events, String kind, String handler)
    {
        for (CodeGraphEvent event : events)
        {
            if (kind.equals(event.getKind())
                    && (handler == null ? event.getHandler() == null : handler.equals(event.getHandler())))
                return event;
        }
        throw new AssertionError("Expected " + kind + " event with handler " + handler);
    }
}

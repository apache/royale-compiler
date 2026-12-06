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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import org.apache.commons.io.FileUtils;

import org.apache.royale.compiler.definitions.IDefinition;
import org.apache.royale.compiler.internal.test.ASTestBase;
import org.apache.royale.compiler.tree.as.IASNode;
import org.apache.royale.compiler.tree.as.IClassNode;
import org.apache.royale.compiler.tree.as.IFileNode;
import org.junit.Test;

public class TestCodeGraphExporter extends ASTestBase
{
    @Test
    public void testClassAndPublicFieldAreCollectedSemantically()
    {
        IClassNode classNode = getClassNode("public class Widget {"
                + "public var label:String;"
                + "private var hidden:Number;"
                + "}");

        CodeGraphModel model = new CodeGraphExporter(project).export(
                Collections.singleton(classNode.getDefinition()), "js", null);

        assertEquals(1, model.getSymbols().size());
        CodeGraphSymbol classSymbol = model.getSymbols().get(0);
        assertEquals("as3://Widget", classSymbol.getId());
        assertEquals("class", classSymbol.getKind());
        assertNotNull(classSymbol.getBaseType());
        assertEquals("Object", classSymbol.getBaseType().getQualifiedName());
        assertTrue(classSymbol.getBaseType().isExternal());
        assertEquals(1, classSymbol.getMembers().size());

        CodeGraphSymbol fieldSymbol = classSymbol.getMembers().get(0);
        assertEquals("as3://Widget#label", fieldSymbol.getId());
        assertEquals("field", fieldSymbol.getKind());
        assertEquals("Widget", fieldSymbol.getDeclaringType().getQualifiedName());
        assertEquals("String", fieldSymbol.getType().getQualifiedName());
        assertTrue(fieldSymbol.getType().isExternal());
        assertEquals(2, model.getExternalSymbols().size());
        assertTrue(model.getExternalSymbols().get(0).isExternal());
        assertTrue(model.getExternalSymbols().get(1).isExternal());
    }

        @Test
        public void testStaticAndInstanceFieldsWithSameNameHaveUniqueIds()
        {
                IClassNode classNode = getClassNode("public class Widget {"
                                + "public static var label:String;"
                                + "public var label:String;"
                                + "}");

                CodeGraphModel model = new CodeGraphExporter(project).export(
                                Collections.singleton(classNode.getDefinition()), "js", null);
                List<CodeGraphSymbol> members = model.getSymbols().get(0).getMembers();
                assertEquals(2, members.size());
                assertEquals("as3://Widget#label:static", members.get(0).getId());
                assertEquals("as3://Widget#label", members.get(1).getId());
        }

    @Test
    public void testCallableMembersAreCollectedSemantically()
    {
        IClassNode classNode = getClassNode("public class Widget {"
                + "public function Widget(value:String) {}"
                + "public function get label():String { return null; }"
                + "public function set label(value:String):void {}"
                + "public function work(required:String, optional:Number = 2, ...rest):Boolean { return true; }"
                + "}");

        CodeGraphModel model = new CodeGraphExporter(project).export(
                Collections.singleton(classNode.getDefinition()), "js", null);
        CodeGraphSymbol classSymbol = model.getSymbols().get(0);
        assertEquals(4, classSymbol.getMembers().size());

        CodeGraphSymbol constructor = findMember(classSymbol, "constructor");
        assertEquals("as3://Widget#constructor(String)", constructor.getId());
        assertEquals("String", constructor.getParameters().get(0).getType().getQualifiedName());

        CodeGraphSymbol getter = findMember(classSymbol, "getter");
        CodeGraphSymbol setter = findMember(classSymbol, "setter");
        assertEquals("as3://Widget#label:get", getter.getId());
        assertEquals("as3://Widget#label:set", setter.getId());
        assertEquals("String", getter.getType().getQualifiedName());
        assertEquals("String", setter.getType().getQualifiedName());

        CodeGraphSymbol method = findMember(classSymbol, "method");
        assertEquals("as3://Widget#work(String,Number,Array)", method.getId());
        assertEquals("Boolean", method.getReturnType().getQualifiedName());
        assertEquals(3, method.getParameters().size());
        assertFalse(method.getParameters().get(0).isOptional());
        assertTrue(method.getParameters().get(1).isOptional());
        assertEquals(2, method.getParameters().get(1).getDefaultValue());
        assertTrue(method.getParameters().get(2).isRest());
    }

    @Test
    public void testMetadataAndAttributesAreCollectedInOrder()
    {
        IClassNode classNode = getClassNode("[Event(name=\"change\", type=\"example.ChangeEvent\")]"
                + "[Bindable(\"selected\")]"
                + "public class Widget {}");

        CodeGraphModel model = new CodeGraphExporter(project).export(
                Collections.singleton(classNode.getDefinition()), "js", null);
        List<CodeGraphMetadata> metadata = model.getSymbols().get(0).getMetadata();

        assertEquals(2, metadata.size());
        assertEquals("Event", metadata.get(0).getName());
        assertEquals("name", metadata.get(0).getAttributes().get(0).getKey());
        assertEquals("change", metadata.get(0).getAttributes().get(0).getValue());
        assertEquals("type", metadata.get(0).getAttributes().get(1).getKey());
        assertEquals("example.ChangeEvent", metadata.get(0).getAttributes().get(1).getValue());
        assertEquals("Bindable", metadata.get(1).getName());
        assertNull(metadata.get(1).getAttributes().get(0).getKey());
        assertEquals("selected", metadata.get(1).getAttributes().get(0).getValue());
    }

        @Test
        public void testPackageDefinitionsAreCollectedSemantically()
        {
                IFileNode fileNode = compileAS("package example {"
                                + "public function parseValue(value:String):Boolean { return true; }"
                                + "public var current:String;"
                                + "public const VERSION:Number = 1;"
                                + "}");
                List<IDefinition> definitions = Arrays.asList(fileNode.getTopLevelDefinitions(true, false));

                CodeGraphModel model = new CodeGraphExporter(project).export(definitions, "js", null);

                assertEquals(3, model.getSymbols().size());
                CodeGraphSymbol function = findSymbol(model, "function");
                assertEquals("as3://example/parseValue(String)", function.getId());
                assertNull(function.getDeclaringType());
                assertEquals("Boolean", function.getReturnType().getQualifiedName());
                assertEquals("String", function.getParameters().get(0).getType().getQualifiedName());
                CodeGraphSymbol variable = findSymbol(model, "variable");
                assertEquals("as3://example/current", variable.getId());
                assertEquals("String", variable.getType().getQualifiedName());
                assertNull(variable.getDeclaringType());
                CodeGraphSymbol constant = findSymbol(model, "constant");
                assertEquals("as3://example/VERSION", constant.getId());
                assertEquals("Number", constant.getType().getQualifiedName());
        }

        @Test
        public void testUnresolvedSignatureTypesAreExplicit()
        {
                IClassNode classNode = getClassNode("public class Widget {"
                                + "public var value:MissingFieldType;"
                                + "public function work(value:MissingParameterType):MissingReturnType { return null; }"
                                + "}");

                CodeGraphModel model = new CodeGraphExporter(project).export(
                                Collections.singleton(classNode.getDefinition()), "js", null);
                CodeGraphSymbol classSymbol = model.getSymbols().get(0);
                CodeGraphSymbol field = findMember(classSymbol, "field");
                CodeGraphSymbol method = findMember(classSymbol, "method");

                assertEquals("MissingFieldType", field.getType().getQualifiedName());
                assertTrue(field.getType().isUnresolved());
                assertEquals("MissingReturnType", method.getReturnType().getQualifiedName());
                assertTrue(method.getReturnType().isUnresolved());
                assertEquals("MissingParameterType", method.getParameters().get(0).getType().getQualifiedName());
                assertTrue(method.getParameters().get(0).getType().isUnresolved());
        }

    @Test
    public void testEventDispatchesAndListenersAreCollected()
    {
        IFileNode fileNode = compileAS("package example {"
                + "public class Widget {"
                + "public static const CHANGE:String = \"change\";"
                + "private var other:Widget;"
                + "public function Widget() {"
                + "addEventListener(CHANGE, changeHandler);"
                + "other.addEventListener(\"select\", function(event:WidgetEvent):void {});"
                + "}"
                + "public function addEventListener(type:String, listener:Function):void {}"
                + "public function dispatchEvent(event:Object):Boolean { return true; }"
                + "public function commit():void {"
                + "dispatchEvent(new WidgetEvent(Widget.CHANGE));"
                + "other.dispatchEvent(\"select\");"
                + "}"
                + "private function changeHandler(event:WidgetEvent):void {}"
                + "}"
                + "}"
                + "class WidgetEvent { public function WidgetEvent(type:String) {} }");
        List<IDefinition> definitions = Arrays.asList(fileNode.getTopLevelDefinitions(true, false));

        CodeGraphModel model = new CodeGraphExporter(project).export(definitions,
                Collections.<IASNode>singletonList(fileNode), "js", null);
        List<CodeGraphEvent> events = model.getSymbols().get(0).getEvents();

        assertEquals(4, events.size());
        CodeGraphEvent listen = events.get(0);
        assertEquals("listen", listen.getKind());
        assertEquals("addEventListener", listen.getVia());
        assertEquals("change", listen.getName());
        assertEquals("as3://example/Widget#CHANGE", listen.getNameConstant().getId());
        assertFalse(listen.getNameConstant().isExternal());
        assertEquals("example.Widget", listen.getTarget().getQualifiedName());
        assertEquals("changeHandler", listen.getHandler());
        assertEquals("WidgetEvent", listen.getEventClass().getQualifiedName());
        assertEquals("Widget", listen.getMember());

        CodeGraphEvent closureListen = events.get(1);
        assertEquals("select", closureListen.getName());
        assertNull(closureListen.getNameConstant());
        assertNull(closureListen.getHandler());
        assertEquals("WidgetEvent", closureListen.getEventClass().getQualifiedName());
        assertEquals("example.Widget", closureListen.getTarget().getQualifiedName());

        CodeGraphEvent dispatch = events.get(2);
        assertEquals("dispatch", dispatch.getKind());
        assertEquals("dispatchEvent", dispatch.getVia());
        assertEquals("change", dispatch.getName());
        assertEquals("as3://example/Widget#CHANGE", dispatch.getNameConstant().getId());
        assertEquals("WidgetEvent", dispatch.getEventClass().getQualifiedName());
        assertEquals("commit", dispatch.getMember());

        CodeGraphEvent stringDispatch = events.get(3);
        assertEquals("select", stringDispatch.getName());
        assertNull(stringDispatch.getEventClass());
        assertEquals("example.Widget", stringDispatch.getTarget().getQualifiedName());
    }

    @Test
    public void testRoyaleSendEventHelpersAreDispatches() throws IOException
    {
        File helper = new File(tempDir, "org/apache/royale/utils/sendEvent.as");
        FileUtils.writeStringToFile(helper, "package org.apache.royale.utils {"
                + "public function sendEvent(dispatcher:Object, event:Object):Boolean { return true; }"
                + "}", "UTF-8");
        try
        {
            IFileNode fileNode = compileAS("package example {"
                    + "import org.apache.royale.utils.sendEvent;"
                    + "public class Widget {"
                    + "public var target:Widget;"
                    + "public function commit():void { sendEvent(target, \"change\"); }"
                    + "}"
                    + "}");
            List<IDefinition> definitions = Arrays.asList(fileNode.getTopLevelDefinitions(true, false));

            CodeGraphModel model = new CodeGraphExporter(project).export(definitions,
                    Collections.<IASNode>singletonList(fileNode), "js", null);
            List<CodeGraphEvent> events = model.getSymbols().get(0).getEvents();

            assertEquals(1, events.size());
            assertEquals("dispatch", events.get(0).getKind());
            assertEquals("org.apache.royale.utils.sendEvent", events.get(0).getVia());
            assertEquals("change", events.get(0).getName());
            assertEquals("example.Widget", events.get(0).getTarget().getQualifiedName());
        }
        finally
        {
            FileUtils.deleteQuietly(new File(tempDir, "org"));
        }
    }

    @Test
    public void testNamedFunctionExpressionHandlersKeepTheirName()
    {
        IFileNode fileNode = compileAS("package example {"
                + "public class Widget {"
                + "public function addEventListener(type:String, listener:Function):void {}"
                + "public function commit():void {"
                + "addEventListener(\"change\", function changeHandler(event:WidgetEvent):void {});"
                + "}"
                + "}"
                + "}"
                + "class WidgetEvent {}");
        List<IDefinition> definitions = Arrays.asList(fileNode.getTopLevelDefinitions(true, false));

        CodeGraphModel model = new CodeGraphExporter(project).export(definitions,
                Collections.<IASNode>singletonList(fileNode), "js", null);
        CodeGraphEvent event = model.getSymbols().get(0).getEvents().get(0);

        assertEquals("changeHandler", event.getHandler());
        assertEquals("WidgetEvent", event.getEventClass().getQualifiedName());
    }

    @Test
    public void testUnexportedEventConstantsAreNotReferenced()
    {
        IFileNode fileNode = compileAS("package example {"
                + "public class Widget {"
                + "private static const CHANGE:String = \"change\";"
                + "public function dispatchEvent(event:Object):Boolean { return true; }"
                + "public function commit():void { dispatchEvent(CHANGE); }"
                + "}"
                + "}");
        List<IDefinition> definitions = Arrays.asList(fileNode.getTopLevelDefinitions(true, false));

        CodeGraphModel model = new CodeGraphExporter(project).export(definitions,
                Collections.<IASNode>singletonList(fileNode), "js", null);
        List<CodeGraphEvent> events = model.getSymbols().get(0).getEvents();

        assertEquals(1, events.size());
        assertEquals("change", events.get(0).getName());
        assertNull(events.get(0).getNameConstant());
    }

    @Test
    public void testStaticEventConstantReferencesUseCollisionAwareIds()
    {
        IFileNode fileNode = compileAS("package example {"
                + "public class Widget {"
                + "public static const CHANGE:String = \"change\";"
                + "public var CHANGE:String;"
                + "public function dispatchEvent(event:Object):Boolean { return true; }"
                + "public function commit():void { dispatchEvent(Widget.CHANGE); }"
                + "}"
                + "}");
        List<IDefinition> definitions = Arrays.asList(fileNode.getTopLevelDefinitions(true, false));

        CodeGraphModel model = new CodeGraphExporter(project).export(definitions,
                Collections.<IASNode>singletonList(fileNode), "js", null);
        CodeGraphEvent event = model.getSymbols().get(0).getEvents().get(0);

        assertEquals("as3://example/Widget#CHANGE:static", event.getNameConstant().getId());
    }

    @Test
    public void testNamedClosuresInFieldInitializersAreNotMembers()
    {
        IFileNode fileNode = compileAS("package example {"
                + "public class Widget {"
                + "private var callback:Function = function emit():void { dispatchEvent(\"change\"); };"
                + "private var forward:Function = function dispatchEvent():void { other.dispatchEvent(\"select\"); };"
                + "private var other:Widget;"
                + "public function dispatchEvent(event:Object):Boolean { return true; }"
                + "}"
                + "}");
        List<IDefinition> definitions = Arrays.asList(fileNode.getTopLevelDefinitions(true, false));

        CodeGraphModel model = new CodeGraphExporter(project).export(definitions,
                Collections.<IASNode>singletonList(fileNode), "js", null);
        List<CodeGraphEvent> events = model.getSymbols().get(0).getEvents();

        assertEquals(2, events.size());
        assertEquals("change", events.get(0).getName());
        assertNull(events.get(0).getMember());
        assertEquals("select", events.get(1).getName());
        assertNull(events.get(1).getMember());
    }

    @Test
    public void testClassReceiversAreRecordedAsClasses()
    {
        IFileNode fileNode = compileAS("package example {"
                + "public class Widget {"
                + "public function commit():void { Hub.dispatchEvent(\"change\"); }"
                + "}"
                + "}"
                + "class Hub { public static function dispatchEvent(event:Object):Boolean { return true; } }");
        List<IDefinition> definitions = Arrays.asList(fileNode.getTopLevelDefinitions(true, false));

        CodeGraphModel model = new CodeGraphExporter(project).export(definitions,
                Collections.<IASNode>singletonList(fileNode), "js", null);
        CodeGraphEvent event = model.getSymbols().get(0).getEvents().get(0);

        assertNotNull(event.getTarget());
        CodeGraphSymbol hub = null;
        for (CodeGraphSymbol external : model.getExternalSymbols())
        {
            if (external.getId().equals(event.getTarget().getId()))
                hub = external;
        }
        assertNotNull(hub);
        assertEquals("class", hub.getKind());
    }

    @Test
    public void testUntypedStringConstantsKeepTheirEventName()
    {
        IFileNode fileNode = compileAS("package example {"
                + "public class Widget {"
                + "public static const CHANGE:* = \"change\";"
                + "public function dispatchEvent(event:Object):Boolean { return true; }"
                + "public function commit():void { dispatchEvent(CHANGE); }"
                + "}"
                + "}");
        List<IDefinition> definitions = Arrays.asList(fileNode.getTopLevelDefinitions(true, false));

        CodeGraphModel model = new CodeGraphExporter(project).export(definitions,
                Collections.<IASNode>singletonList(fileNode), "js", null);
        CodeGraphEvent event = model.getSymbols().get(0).getEvents().get(0);

        assertEquals("change", event.getName());
        assertEquals("as3://example/Widget#CHANGE", event.getNameConstant().getId());
        assertNull(event.getEventClass());
    }

    @Test
    public void testEventForwardingMethodsAreNotRecorded()
    {
        IFileNode fileNode = compileAS("package example {"
                + "public class Dispatcher extends Base {"
                + "override public function addEventListener(type:String, listener:Function):void {"
                + "super.addEventListener(type, listener);"
                + "}"
                + "override public function dispatchEvent(event:Object):Boolean {"
                + "return super.dispatchEvent(event);"
                + "}"
                + "}"
                + "}"
                + "class Base {"
                + "public function addEventListener(type:String, listener:Function):void {}"
                + "public function dispatchEvent(event:Object):Boolean { return true; }"
                + "}");
        List<IDefinition> definitions = Arrays.asList(fileNode.getTopLevelDefinitions(true, false));

        CodeGraphModel model = new CodeGraphExporter(project).export(definitions,
                Collections.<IASNode>singletonList(fileNode), "js", null);

        assertTrue(model.getSymbols().get(0).getEvents().isEmpty());
    }

    @Test
    public void testEventsAreOnlyCollectedWhenSyntaxTreesAreProvided()
    {
        IFileNode fileNode = compileAS("package example {"
                + "public class Widget {"
                + "public function commit():void { dispatchEvent(\"change\"); }"
                + "public function dispatchEvent(event:Object):Boolean { return true; }"
                + "}"
                + "}");
        List<IDefinition> definitions = Arrays.asList(fileNode.getTopLevelDefinitions(true, false));

        CodeGraphModel model = new CodeGraphExporter(project).export(definitions, "js", null);

        assertTrue(model.getSymbols().get(0).getEvents().isEmpty());
    }

        private CodeGraphSymbol findSymbol(CodeGraphModel model, String kind)
        {
                for (CodeGraphSymbol symbol : model.getSymbols())
                {
                        if (kind.equals(symbol.getKind()))
                                return symbol;
                }
                throw new AssertionError("Expected " + kind + " symbol");
        }

    private CodeGraphSymbol findMember(CodeGraphSymbol owner, String kind)
    {
        for (CodeGraphSymbol member : owner.getMembers())
        {
            if (kind.equals(member.getKind()))
                return member;
        }
        throw new AssertionError("Expected " + kind + " member in " + owner.getId());
    }
}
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.apache.royale.compiler.definitions.IClassDefinition;
import org.apache.royale.compiler.definitions.IConstantDefinition;
import org.apache.royale.compiler.definitions.IDefinition;
import org.apache.royale.compiler.definitions.IEventDefinition;
import org.apache.royale.compiler.definitions.IFunctionDefinition;
import org.apache.royale.compiler.definitions.IInterfaceDefinition;
import org.apache.royale.compiler.definitions.IParameterDefinition;
import org.apache.royale.compiler.definitions.ITypeDefinition;
import org.apache.royale.compiler.internal.tree.as.FunctionNode;
import org.apache.royale.compiler.problems.ICompilerProblem;
import org.apache.royale.compiler.projects.ICompilerProject;
import org.apache.royale.compiler.tree.as.IASNode;
import org.apache.royale.compiler.tree.as.IClassNode;
import org.apache.royale.compiler.tree.as.IExpressionNode;
import org.apache.royale.compiler.tree.as.IFunctionCallNode;
import org.apache.royale.compiler.tree.as.IFunctionNode;
import org.apache.royale.compiler.tree.as.IFunctionObjectNode;
import org.apache.royale.compiler.tree.as.IIdentifierNode;
import org.apache.royale.compiler.tree.as.ILanguageIdentifierNode;
import org.apache.royale.compiler.tree.as.ILanguageIdentifierNode.LanguageIdentifierKind;
import org.apache.royale.compiler.tree.as.ILiteralNode;
import org.apache.royale.compiler.tree.as.ILiteralNode.LiteralType;
import org.apache.royale.compiler.tree.as.IMemberAccessExpressionNode;
import org.apache.royale.compiler.tree.mxml.IMXMLClassDefinitionNode;
import org.apache.royale.compiler.tree.mxml.IMXMLClassReferenceNode;
import org.apache.royale.compiler.tree.mxml.IMXMLEventSpecifierNode;

/**
 * Collects event dispatches and listener registrations from syntax trees and
 * attaches them to the exported graph type that contains them.
 */
final class CodeGraphEventCollector
{
    private static final String ADD_EVENT_LISTENER = "addEventListener";
    private static final String DISPATCH_EVENT = "dispatchEvent";
    private static final String VIA_MXML = "mxml";
    private static final Set<String> DISPATCH_FUNCTION_NAMES = new HashSet<String>(Arrays.asList(
            "sendEvent", "sendStrandEvent", "sendBeadEvent"));
    private static final String DISPATCH_FUNCTION_PACKAGE = "org.apache.royale.utils";

    private final ICompilerProject project;
    private final CodeGraphExporter exporter;
    private final Map<String, CodeGraphSymbol> typeSymbols;

    CodeGraphEventCollector(ICompilerProject project, CodeGraphExporter exporter,
            Map<String, CodeGraphSymbol> typeSymbols)
    {
        this.project = project;
        this.exporter = exporter;
        this.typeSymbols = typeSymbols;
    }

    void collect(Collection<IASNode> syntaxTrees)
    {
        for (IASNode syntaxTree : syntaxTrees)
        {
            if (syntaxTree != null)
                visit(syntaxTree, null, null);
        }
    }

    private void visit(IASNode node, ITypeDefinition type, String member)
    {
        ITypeDefinition nodeType = getDeclaredType(node);
        if (nodeType != null)
        {
            // Events inside a class that is not exported, such as an MXML
            // <fx:Component>, belong to that class, not to the enclosing type.
            if (!typeSymbols.containsKey(nodeType.getQualifiedName()))
                return;
            type = nodeType;
            member = null;
        }
        else if (member == null && type != null && isMemberFunction(node))
            member = ((IFunctionNode)node).getName();
        if (type != null)
        {
            if (node instanceof IFunctionCallNode)
                collectCall((IFunctionCallNode)node, type, member);
            else if (node instanceof IMXMLEventSpecifierNode)
                collectMXMLEvent((IMXMLEventSpecifierNode)node, type);
        }
        // Function bodies are parsed on demand and may already have been
        // discarded after code generation. Parse them for the walk and release
        // them again afterwards. Problems were reported by the compilation.
        FunctionNode functionNode = node instanceof FunctionNode ? (FunctionNode)node : null;
        if (functionNode != null && type == null)
            return;
        if (functionNode != null)
            functionNode.parseFunctionBody(new ArrayList<ICompilerProblem>());
        try
        {
            int childCount = node.getChildCount();
            for (int i = 0; i < childCount; i++)
            {
                IASNode child = node.getChild(i);
                if (child != null)
                    visit(child, type, member);
            }
        }
        finally
        {
            if (functionNode != null)
                functionNode.discardFunctionBody();
        }
    }

    /**
     * Returns true for a method or accessor declared directly in a type, but
     * not for a function expression in a field initializer or a function
     * nested inside one.
     */
    private boolean isMemberFunction(IASNode node)
    {
        if (!(node instanceof IFunctionNode) || node.getParent() instanceof IFunctionObjectNode)
            return false;
        IFunctionDefinition definition = ((IFunctionNode)node).getDefinition();
        String name = ((IFunctionNode)node).getName();
        return definition != null && definition.getParent() instanceof ITypeDefinition
                && name != null && !name.isEmpty();
    }

    private ITypeDefinition getDeclaredType(IASNode node)
    {
        if (node instanceof IClassNode)
            return ((IClassNode)node).getDefinition();
        if (node instanceof IMXMLClassDefinitionNode)
            return ((IMXMLClassDefinitionNode)node).getClassDefinition();
        return null;
    }

    private void collectCall(IFunctionCallNode call, ITypeDefinition type, String member)
    {
        if (call.isNewExpression())
            return;
        String calledName = getCalledName(call);
        IExpressionNode[] arguments = call.getArgumentNodes();
        if (ADD_EVENT_LISTENER.equals(calledName) && arguments.length >= 2)
        {
            // A method that forwards to addEventListener is not itself a registration.
            if (ADD_EVENT_LISTENER.equals(member))
                return;
            CodeGraphEvent event = createEvent(CodeGraphEvent.KIND_LISTEN, ADD_EVENT_LISTENER, call, type, member);
            event.setTarget(resolveReceiver(call, type));
            setEventName(event, arguments[0]);
            setHandler(event, arguments[1]);
            addEvent(type, event);
        }
        else if (DISPATCH_EVENT.equals(calledName) && arguments.length >= 1)
        {
            if (DISPATCH_EVENT.equals(member))
                return;
            CodeGraphEvent event = createEvent(CodeGraphEvent.KIND_DISPATCH, DISPATCH_EVENT, call, type, member);
            event.setTarget(resolveReceiver(call, type));
            setDispatchedEvent(event, arguments[0]);
            addEvent(type, event);
        }
        else if (DISPATCH_FUNCTION_NAMES.contains(calledName) && arguments.length >= 2)
        {
            IDefinition called = call.resolveCalledExpression(project);
            if (!(called instanceof IFunctionDefinition)
                    || !DISPATCH_FUNCTION_PACKAGE.equals(called.getPackageName())
                    || called.getAncestorOfType(ITypeDefinition.class) != null)
                return;
            CodeGraphEvent event = createEvent(CodeGraphEvent.KIND_DISPATCH, called.getQualifiedName(), call,
                    type, member);
            event.setTarget(exporter.createTypeReference(resolveTargetType(arguments[0])));
            setDispatchedEvent(event, arguments[1]);
            addEvent(type, event);
        }
    }

    private void collectMXMLEvent(IMXMLEventSpecifierNode node, ITypeDefinition type)
    {
        CodeGraphEvent event = createEvent(CodeGraphEvent.KIND_LISTEN, VIA_MXML, node, type, null);
        event.setName(node.getName());
        IDefinition definition = node.getDefinition();
        if (definition instanceof IEventDefinition)
            event.setEventClass(exporter.createTypeReference(definition.resolveType(project)));
        IASNode parent = node.getParent();
        if (parent instanceof IMXMLClassDefinitionNode)
            event.setTarget(exporter.createTypeReference(((IMXMLClassDefinitionNode)parent).getClassDefinition()));
        else if (parent instanceof IMXMLClassReferenceNode)
            event.setTarget(exporter.createTypeReference(
                    ((IMXMLClassReferenceNode)parent).getClassReference(project)));
        IASNode[] statements = node.getASNodes();
        if (statements != null && statements.length == 1 && statements[0] instanceof IFunctionCallNode)
        {
            IFunctionCallNode call = (IFunctionCallNode)statements[0];
            if (!call.isNewExpression())
            {
                String handler = getCalledName(call);
                if (handler != null && !handler.isEmpty())
                    event.setHandler(handler);
            }
        }
        addEvent(type, event);
    }

    private String getCalledName(IFunctionCallNode call)
    {
        IExpressionNode nameNode = call.getNameNode();
        if (nameNode instanceof IMemberAccessExpressionNode)
            nameNode = ((IMemberAccessExpressionNode)nameNode).getRightOperandNode();
        return nameNode instanceof IIdentifierNode ? ((IIdentifierNode)nameNode).getName() : null;
    }

    private CodeGraphReference resolveReceiver(IFunctionCallNode call, ITypeDefinition type)
    {
        IExpressionNode nameNode = call.getNameNode();
        if (!(nameNode instanceof IMemberAccessExpressionNode))
            return exporter.createTypeReference(type);
        IExpressionNode receiver = ((IMemberAccessExpressionNode)nameNode).getLeftOperandNode();
        if (receiver instanceof ILanguageIdentifierNode
                && ((ILanguageIdentifierNode)receiver).getKind() == LanguageIdentifierKind.SUPER)
            return exporter.createTypeReference(type);
        return exporter.createTypeReference(resolveTargetType(receiver));
    }

    /**
     * Returns the type an event is dispatched on or listened to. A class or
     * interface named directly, as in {@code SomeClass.dispatchEvent(...)},
     * is the target itself rather than its class traits.
     */
    private ITypeDefinition resolveTargetType(IExpressionNode expression)
    {
        IDefinition definition = expression.resolve(project);
        if (definition instanceof IClassDefinition || definition instanceof IInterfaceDefinition)
            return (ITypeDefinition)definition;
        return expression.resolveType(project);
    }

    private void setDispatchedEvent(CodeGraphEvent event, IExpressionNode argument)
    {
        if (argument instanceof IFunctionCallNode && ((IFunctionCallNode)argument).isNewExpression())
        {
            IFunctionCallNode construction = (IFunctionCallNode)argument;
            IDefinition eventClass = construction.getNameNode().resolve(project);
            if (eventClass instanceof IFunctionDefinition && ((IFunctionDefinition)eventClass).isConstructor())
                eventClass = eventClass.getAncestorOfType(IClassDefinition.class);
            if (eventClass instanceof IClassDefinition)
                event.setEventClass(exporter.createTypeReference((IClassDefinition)eventClass));
            IExpressionNode[] arguments = construction.getArgumentNodes();
            if (arguments.length > 0)
                setEventName(event, arguments[0]);
            return;
        }
        ITypeDefinition argumentType = argument.resolveType(project);
        if (isStringValue(argument, argumentType))
            setEventName(event, argument);
        else if (argumentType != null && !"Object".equals(argumentType.getQualifiedName()))
            event.setEventClass(exporter.createTypeReference(argumentType));
    }

    /**
     * Returns true when the expression is a string: a string literal, a
     * constant with a string initial value whatever its declared type, or an
     * expression typed as String.
     */
    private boolean isStringValue(IExpressionNode expression, ITypeDefinition type)
    {
        if (expression instanceof ILiteralNode)
            return ((ILiteralNode)expression).getLiteralType() == LiteralType.STRING;
        IDefinition definition = expression.resolve(project);
        if (definition instanceof IConstantDefinition
                && ((IConstantDefinition)definition).resolveInitialValue(project) instanceof String)
            return true;
        return type != null && "String".equals(type.getQualifiedName());
    }

    private void setEventName(CodeGraphEvent event, IExpressionNode expression)
    {
        if (expression instanceof ILiteralNode)
        {
            ILiteralNode literal = (ILiteralNode)expression;
            if (literal.getLiteralType() == LiteralType.STRING)
                event.setName(literal.getValue());
            return;
        }
        IDefinition definition = expression.resolve(project);
        if (!(definition instanceof IConstantDefinition))
            return;
        IConstantDefinition constant = (IConstantDefinition)definition;
        Object value = constant.resolveInitialValue(project);
        if (value instanceof String)
            event.setName((String)value);
        if (constant.getAncestorOfType(IFunctionDefinition.class) == null)
            event.setNameConstant(exporter.createConstantReference(constant));
    }

    private void setHandler(CodeGraphEvent event, IExpressionNode expression)
    {
        IFunctionDefinition handler = null;
        if (expression instanceof IFunctionObjectNode)
        {
            IFunctionNode functionNode = ((IFunctionObjectNode)expression).getFunctionNode();
            handler = functionNode.getDefinition();
            String name = functionNode.getName();
            if (name != null && !name.isEmpty())
                event.setHandler(name);
        }
        else
        {
            IDefinition definition = expression.resolve(project);
            if (definition instanceof IFunctionDefinition)
            {
                handler = (IFunctionDefinition)definition;
                event.setHandler(handler.getBaseName());
            }
        }
        if (handler == null)
            return;
        IParameterDefinition[] parameters = handler.getParameters();
        if (parameters.length > 0)
            event.setEventClass(exporter.createTypeReference(parameters[0].resolveType(project)));
    }

    private CodeGraphEvent createEvent(String kind, String via, IASNode node, ITypeDefinition type, String member)
    {
        CodeGraphEvent event = new CodeGraphEvent(kind, via, Math.max(node.getLine(), 0) + 1,
                Math.max(node.getColumn(), 0));
        event.setMember(member);
        String nodeSource = node.getSourcePath();
        String typeSource = type.getContainingSourceFilePath(project);
        if (nodeSource != null && typeSource != null && !exporter.isSameFile(nodeSource, typeSource))
            event.setSource(exporter.toPortableSource(nodeSource));
        return event;
    }

    private void addEvent(ITypeDefinition type, CodeGraphEvent event)
    {
        typeSymbols.get(type.getQualifiedName()).addEvent(event);
    }
}

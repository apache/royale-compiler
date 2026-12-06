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

/**
 * A statically discovered event dispatch or listener registration inside a
 * graph type.
 */
public final class CodeGraphEvent
{
    public static final String KIND_DISPATCH = "dispatch";
    public static final String KIND_LISTEN = "listen";

    private final String kind;
    private final String via;
    private final int line;
    private final int column;
    private String name;
    private CodeGraphReference nameConstant;
    private CodeGraphReference eventClass;
    private CodeGraphReference target;
    private String handler;
    private String member;
    private String source;

    public CodeGraphEvent(String kind, String via, int line, int column)
    {
        this.kind = kind;
        this.via = via;
        this.line = line;
        this.column = column;
    }

    public String getKind()
    {
        return kind;
    }

    public String getVia()
    {
        return via;
    }

    public int getLine()
    {
        return line;
    }

    public int getColumn()
    {
        return column;
    }

    public String getName()
    {
        return name;
    }

    public void setName(String name)
    {
        this.name = name;
    }

    public CodeGraphReference getNameConstant()
    {
        return nameConstant;
    }

    public void setNameConstant(CodeGraphReference nameConstant)
    {
        this.nameConstant = nameConstant;
    }

    public CodeGraphReference getEventClass()
    {
        return eventClass;
    }

    public void setEventClass(CodeGraphReference eventClass)
    {
        this.eventClass = eventClass;
    }

    public CodeGraphReference getTarget()
    {
        return target;
    }

    public void setTarget(CodeGraphReference target)
    {
        this.target = target;
    }

    public String getHandler()
    {
        return handler;
    }

    public void setHandler(String handler)
    {
        this.handler = handler;
    }

    public String getMember()
    {
        return member;
    }

    public void setMember(String member)
    {
        this.member = member;
    }

    public String getSource()
    {
        return source;
    }

    public void setSource(String source)
    {
        this.source = source;
    }
}

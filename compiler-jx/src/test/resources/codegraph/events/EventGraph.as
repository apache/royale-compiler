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
package codegraph.events
{
    [Event(name="complete", type="codegraph.events.EventGraphEvent")]
    public class EventGraph
    {
        private var source:EventGraph;

        public function EventGraph()
        {
            source.addEventListener(EventGraphEvent.COMPLETE, completeHandler);
        }

        public function addEventListener(type:String, listener:Function):void
        {
        }

        public function dispatchEvent(event:Object):Boolean
        {
            return true;
        }

        public function finish():void
        {
            dispatchEvent(new EventGraphEvent(EventGraphEvent.COMPLETE));
            source.dispatchEvent("progress");
            dispatchEvent(new EventGraphEvent(EventGraphEvent.RESET));
        }

        private function completeHandler(event:EventGraphEvent):void
        {
        }
    }
}

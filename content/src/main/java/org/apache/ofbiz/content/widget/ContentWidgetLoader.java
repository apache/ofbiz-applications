/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 *******************************************************************************/
package org.apache.ofbiz.content.widget;

import org.apache.ofbiz.base.util.Debug;
import org.apache.ofbiz.widget.WidgetFactory;
import org.apache.ofbiz.widget.WidgetLoader;

/**
 * Adds the {@code content} and {@code sub-content} elements of the content component to the screen widgets.
 */
public class ContentWidgetLoader implements WidgetLoader {
    private static final String MODULE = ContentWidgetLoader.class.getName();

    @Override
    public void loadWidgets() {
        try {
            WidgetFactory.registerScreenWidget(ContentWidget.TAG_NAME, ContentWidget.class);
            WidgetFactory.registerScreenWidget(SubContentWidget.TAG_NAME, SubContentWidget.class);
        } catch (NoSuchMethodException e) {
            Debug.logError(e, "Could not register the content screen widgets", MODULE);
        }
    }
}

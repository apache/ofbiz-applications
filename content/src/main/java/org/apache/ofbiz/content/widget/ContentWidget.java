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

import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.apache.ofbiz.base.util.Debug;
import org.apache.ofbiz.base.util.GeneralException;
import org.apache.ofbiz.base.util.UtilFormatOut;
import org.apache.ofbiz.base.util.UtilGenerics;
import org.apache.ofbiz.base.util.UtilMisc;
import org.apache.ofbiz.base.util.UtilValidate;
import org.apache.ofbiz.base.util.UtilXml;
import org.apache.ofbiz.base.util.collections.MapStack;
import org.apache.ofbiz.base.util.string.FlexibleStringExpander;
import org.apache.ofbiz.content.content.ContentWorker;
import org.apache.ofbiz.content.data.DataResourceWorker;
import org.apache.ofbiz.entity.Delegator;
import org.apache.ofbiz.entity.GenericEntityException;
import org.apache.ofbiz.entity.GenericValue;
import org.apache.ofbiz.entity.util.EntityQuery;
import org.apache.ofbiz.service.LocalDispatcher;
import org.apache.ofbiz.webapp.control.RequestHandler;
import org.apache.ofbiz.widget.model.ModelScreen;
import org.apache.ofbiz.widget.model.ModelScreenWidget;
import org.apache.ofbiz.widget.model.ModelWidgetVisitor;
import org.apache.ofbiz.widget.renderer.ScreenStringRenderer;
import org.apache.ofbiz.widget.renderer.xlsx.XlsxScreenStringRenderer;
import org.w3c.dom.Element;

/**
 * The {@code content} screen element: renders a Content or a DataResource.
 */
@SuppressWarnings("serial")
public final class ContentWidget extends ModelScreenWidget {
    private static final String MODULE = ContentWidget.class.getName();
    public static final String TAG_NAME = "content";

    private final FlexibleStringExpander contentId;
    private final FlexibleStringExpander editRequest;
    private final FlexibleStringExpander editContainerStyle;
    private final FlexibleStringExpander enableEditName;
    private final boolean xmlEscape;
    private final FlexibleStringExpander dataResourceId;

    public ContentWidget(ModelScreen modelScreen, Element subContentElement) {
        super(modelScreen, subContentElement);
        this.contentId = FlexibleStringExpander.getInstance(subContentElement.getAttribute("content-id"));
        this.dataResourceId = FlexibleStringExpander.getInstance(subContentElement.getAttribute("dataresource-id"));
        this.editRequest = FlexibleStringExpander.getInstance(subContentElement.getAttribute("edit-request"));
        this.editContainerStyle = FlexibleStringExpander.getInstance(
                UtilXml.elementAttribute(subContentElement, "edit-container-style", "editWrapper"));
        this.enableEditName = FlexibleStringExpander.getInstance(
                UtilXml.elementAttribute(subContentElement, "enable-edit-name", "enableEdit"));
        this.xmlEscape = "true".equals(subContentElement.getAttribute("xml-escape"));
    }

    @Override
    public void renderWidgetString(Appendable writer, Map<String, Object> context, ScreenStringRenderer screenStringRenderer) {
        try {
            // pushing the contentId on the context as "contentId" is done
            // because many times there will be embedded "subcontent" elements
            // that use the syntax: <subcontent content-id="${contentId}"...
            // and this is a step to make sure that it is there.
            Delegator delegator = (Delegator) context.get("delegator");
            GenericValue content = null;
            String expandedDataResourceId = getDataResourceId(context);
            String expandedContentId = getContentId(context);
            if (!(context instanceof MapStack<?>)) {
                context = MapStack.create(context);
            }

            // This is an important step to make sure that the current contentId is in the context
            // as templates that contain "subcontent" elements will expect to find the master
            // contentId in the context as "contentId".
            UtilGenerics.<MapStack<String>>cast(context).push();
            context.put("contentId", expandedContentId);

            if (expandedDataResourceId.isEmpty()) {
                if (!expandedContentId.isEmpty()) {
                    content = EntityQuery.use(delegator).from("Content").where("contentId", expandedContentId).cache().queryOne();
                } else {
                    String errMsg = "contentId is empty.";
                    Debug.logError(errMsg, MODULE);
                    return;
                }
                if (content != null) {
                    if (content.get("dataResourceId") != null) {
                        expandedDataResourceId = content.getString("dataResourceId");
                    }
                } else {
                    String errMsg = "Could not find content with contentId [" + expandedContentId + "] ";
                    Debug.logError(errMsg, MODULE);
                    throw new RuntimeException(errMsg);
                }
            }

            GenericValue dataResource = null;
            if (!expandedDataResourceId.isEmpty()) {
                dataResource = EntityQuery.use(delegator).from("DataResource").where("dataResourceId", expandedDataResourceId).cache().queryOne();
            }

            String mimeTypeId = null;
            if (dataResource != null) {
                mimeTypeId = dataResource.getString("mimeTypeId");
            }
            if (content != null) {
                mimeTypeId = content.getString("mimeTypeId");
            }

            // This is to render an image only, not an application document
            if (!(mimeTypeId != null && mimeTypeId.indexOf("application") >= 0) && !(screenStringRenderer instanceof XlsxScreenStringRenderer)) {
                renderContentBegin(writer, context, screenStringRenderer);
                renderContentBody(writer, context);
                renderContentEnd(writer, context, screenStringRenderer);
            }
            UtilGenerics.<MapStack<String>>cast(context).pop();
        } catch (IOException | GenericEntityException e) {
            String errMsg = "Error rendering content with contentId [" + getContentId(context) + "]: " + e.toString();
            Debug.logError(e, errMsg, MODULE);
            throw new RuntimeException(errMsg);
        }
    }

    public String getContentId(Map<String, Object> context) {
        return this.contentId.expandString(context);
    }

    public String getDataResourceId() {
        return this.dataResourceId.getOriginal();
    }

    public String getDataResourceId(Map<String, Object> context) {
        return this.dataResourceId.expandString(context);
    }

    public String getEditRequest(Map<String, Object> context) {
        return this.editRequest.expandString(context);
    }

    public String getEditContainerStyle(Map<String, Object> context) {
        return this.editContainerStyle.expandString(context);
    }

    public String getEnableEditName(Map<String, Object> context) {
        return this.enableEditName.expandString(context);
    }

    public boolean xmlEscape() {
        return this.xmlEscape;
    }

    @Override
    public void accept(ModelWidgetVisitor visitor) throws Exception {
        // the visitors only know the widgets of the framework
    }

    public FlexibleStringExpander getContentId() {
        return contentId;
    }

    public FlexibleStringExpander getEditRequest() {
        return editRequest;
    }

    public FlexibleStringExpander getEditContainerStyle() {
        return editContainerStyle;
    }

    public FlexibleStringExpander getEnableEditName() {
        return enableEditName;
    }

    private void renderContentBegin(Appendable writer, Map<String, Object> context, ScreenStringRenderer screenStringRenderer) throws IOException {
        String editRequest = getEditRequest(context);
        String enableEditName = getEnableEditName(context);
        String enableEditValue = (String) context.get(enableEditName);

        if (Debug.verboseOn()) {
            Debug.logVerbose("directEditRequest:" + editRequest, MODULE);
        }

        if ("html".equals(screenStringRenderer.getRendererName()) && UtilValidate.isNotEmpty(editRequest) && "true".equals(enableEditValue)) {
            writer.append("<div class=" + getEditContainerStyle(context) + ">");
        }
    }

    private void renderContentBody(Appendable writer, Map<String, Object> context) throws IOException {
        Locale locale = UtilMisc.ensureLocale(context.get("locale"));
        String mimeTypeId = "text/html";
        String expandedContentId = getContentId(context);
        String expandedDataResourceId = getDataResourceId(context);
        String renderedContent = null;
        LocalDispatcher dispatcher = (LocalDispatcher) context.get("dispatcher");
        Delegator delegator = (Delegator) context.get("delegator");

        // make a new map for content rendering; so our current map does not get clobbered
        Map<String, Object> contentContext = new HashMap<>();
        contentContext.putAll(context);
        String dataResourceId = (String) contentContext.get("dataResourceId");
        if (Debug.verboseOn()) {
            Debug.logVerbose("expandedContentId:" + expandedContentId, MODULE);
        }

        try {
            if (UtilValidate.isNotEmpty(dataResourceId)) {
                renderedContent = DataResourceWorker.renderDataResourceAsText(null, delegator, dataResourceId,
                        contentContext, locale, mimeTypeId, false);
            } else if (UtilValidate.isNotEmpty(expandedContentId)) {
                renderedContent = ContentWorker.renderContentAsText(dispatcher, expandedContentId, contentContext,
                        locale, mimeTypeId, true);
            } else if (UtilValidate.isNotEmpty(expandedDataResourceId)) {
                renderedContent = DataResourceWorker.renderDataResourceAsText(null, delegator,
                        expandedDataResourceId, contentContext, locale, mimeTypeId, false);
            }
            if (UtilValidate.isEmpty(renderedContent)) {
                String editRequest = getEditRequest(context);
                if (UtilValidate.isNotEmpty(editRequest)) {
                    ContentWorker.renderContentAsText(dispatcher, "NOCONTENTFOUND", writer,
                            contentContext, locale, mimeTypeId, null, null, true);
                }
            } else {
                if (xmlEscape()) {
                    renderedContent = UtilFormatOut.encodeXmlValue(renderedContent);
                }

                writer.append(renderedContent);
            }

        } catch (GeneralException | IOException e) {
            String errMsg = "Error rendering included content with id [" + expandedContentId + "] : " + e.toString();
            Debug.logError(e, errMsg, MODULE);
        }
    }

    private void renderContentEnd(Appendable writer, Map<String, Object> context, ScreenStringRenderer screenStringRenderer) throws IOException {
        String expandedContentId = getContentId(context);
        String editMode = "Edit";
        String editRequest = getEditRequest(context);
        String enableEditName = getEnableEditName(context);
        String enableEditValue = (String) context.get(enableEditName);
        String urlString = "";
        if (editRequest != null && editRequest.toUpperCase(Locale.getDefault()).indexOf("IMAGE") < 0) {
            editMode += " Image";
        }

        if (UtilValidate.isNotEmpty(editRequest) && "true".equals(enableEditValue)) {
            HttpServletResponse response = (HttpServletResponse) context.get("response");
            HttpServletRequest request = (HttpServletRequest) context.get("request");
            if (request != null && response != null) {
                if (editRequest.indexOf('?') < 0) {
                    editRequest += "?";
                } else {
                    editRequest += "&amp;";
                }
                editRequest += "contentId=" + expandedContentId;
                RequestHandler rh = RequestHandler.from(request);
                urlString = rh.makeLink(request, response, editRequest, false, false, false);
            }

            if ("html".equals(screenStringRenderer.getRendererName())) {
                writer.append("<a href=\"" + (urlString == null ? "" : urlString) + "\">" + editMode + "</a></div>");
            }
        }
    }
}

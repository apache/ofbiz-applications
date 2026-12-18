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
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.apache.ofbiz.base.util.Debug;
import org.apache.ofbiz.base.util.GeneralException;
import org.apache.ofbiz.base.util.UtilCodec;
import org.apache.ofbiz.base.util.UtilFormatOut;
import org.apache.ofbiz.base.util.UtilMisc;
import org.apache.ofbiz.base.util.UtilValidate;
import org.apache.ofbiz.base.util.UtilXml;
import org.apache.ofbiz.base.util.string.FlexibleStringExpander;
import org.apache.ofbiz.content.content.ContentWorker;
import org.apache.ofbiz.service.LocalDispatcher;
import org.apache.ofbiz.webapp.control.RequestHandler;
import org.apache.ofbiz.widget.model.ModelScreen;
import org.apache.ofbiz.widget.model.ModelScreenWidget;
import org.apache.ofbiz.widget.model.ModelWidgetVisitor;
import org.apache.ofbiz.widget.renderer.ScreenStringRenderer;
import org.apache.ofbiz.widget.renderer.xlsx.XlsxScreenStringRenderer;
import org.w3c.dom.Element;

/**
 * The {@code sub-content} screen element: renders the content associated with a Content under a map key.
 */
@SuppressWarnings("serial")
public final class SubContentWidget extends ModelScreenWidget {
    private static final String MODULE = SubContentWidget.class.getName();
    public static final String TAG_NAME = "sub-content";
    private final FlexibleStringExpander contentId;
    private final FlexibleStringExpander mapKey;
    private final FlexibleStringExpander editRequest;
    private final FlexibleStringExpander editContainerStyle;
    private final FlexibleStringExpander enableEditName;
    private final boolean xmlEscape;

    public SubContentWidget(ModelScreen modelScreen, Element subContentElement) {
        super(modelScreen, subContentElement);
        this.contentId = FlexibleStringExpander.getInstance(subContentElement.getAttribute("content-id"));
        String mapKey = subContentElement.getAttribute("map-key");
        if (mapKey.isEmpty()) {
            mapKey = subContentElement.getAttribute("assoc-name");
        }
        this.mapKey = FlexibleStringExpander.getInstance(mapKey);
        this.editRequest = FlexibleStringExpander.getInstance(subContentElement.getAttribute("edit-request"));
        this.editContainerStyle = FlexibleStringExpander.getInstance(
                UtilXml.elementAttribute(subContentElement, "edit-container-style", "editWrapper"));
        this.enableEditName = FlexibleStringExpander.getInstance(
                UtilXml.elementAttribute(subContentElement, "enable-edit-name", "enableEdit"));
        this.xmlEscape = "true".equals(subContentElement.getAttribute("xml-escape"));
    }

    @Override
    public void renderWidgetString(Appendable writer, Map<String, Object> context, ScreenStringRenderer screenStringRenderer) {
        if (screenStringRenderer instanceof XlsxScreenStringRenderer) {
            return;
        }
        try {
            renderSubContentBegin(writer, context, screenStringRenderer);
            renderSubContentBody(writer, context);
            renderSubContentEnd(writer, context, screenStringRenderer);
        } catch (IOException e) {
            String errMsg = "Error rendering subContent with contentId [" + getContentId(context) + "]: " + e.toString();
            Debug.logError(e, errMsg, MODULE);
            throw new RuntimeException(errMsg);
        }
    }

    public String getContentId(Map<String, Object> context) {
        return this.contentId.expandString(context);
    }

    public String getMapKey(Map<String, Object> context) {
        return this.mapKey.expandString(context);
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

    private void renderSubContentBegin(Appendable writer, Map<String, Object> context, ScreenStringRenderer screenStringRenderer) throws IOException {
        String enableEditName = getEnableEditName(context);
        String enableEditValue = (String) context.get(enableEditName);

        if ("html".equals(screenStringRenderer.getRendererName()) && UtilValidate.isNotEmpty(getEditRequest(context))
                && "true".equals(enableEditValue)) {
            writer.append("<div class=\"" + UtilCodec.getEncoder("html").encode(getEditContainerStyle(context)) + "\">");
        }
    }

    private void renderSubContentBody(Appendable writer, Map<String, Object> context) throws IOException {
        Locale locale = UtilMisc.ensureLocale(context.get("locale"));
        String mimeTypeId = "text/html";
        String expandedContentId = getContentId(context);
        String expandedMapKey = getMapKey(context);
        String renderedContent = "";
        LocalDispatcher dispatcher = (LocalDispatcher) context.get("dispatcher");

        // create a new map for the content rendering; so our current context does not get overwritten!
        Map<String, Object> contentContext = new HashMap<>();
        contentContext.putAll(context);

        try {
            renderedContent = ContentWorker.renderSubContentAsText(dispatcher, expandedContentId, expandedMapKey,
                    contentContext, locale, mimeTypeId, true);
            if (UtilValidate.isEmpty(renderedContent)) {
                String editRequest = getEditRequest(context);
                if (UtilValidate.isNotEmpty(editRequest)) {
                    ContentWorker.renderContentAsText(dispatcher, "NOCONTENTFOUND", writer, contentContext, locale,
                            mimeTypeId, null, null, true);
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

    private void renderSubContentEnd(Appendable writer, Map<String, Object> context, ScreenStringRenderer screenStringRenderer) throws IOException {
        String editMode = "Edit";
        String editRequest = getEditRequest(context);
        String enableEditName = getEnableEditName(context);
        String enableEditValue = (String) context.get(enableEditName);
        String expandedContentId = getContentId(context);
        String expandedMapKey = getMapKey(context);
        String urlString = "";
        if (editRequest.toUpperCase(Locale.ROOT).contains("IMAGE")) {
            editMode += " Image";
        }
        if (UtilValidate.isNotEmpty(editRequest) && "true".equals(enableEditValue)) {
            HttpServletResponse response = (HttpServletResponse) context.get("response");
            HttpServletRequest request = (HttpServletRequest) context.get("request");
            if (request != null && response != null) {
                if (editRequest.indexOf('?') < 0) {
                    editRequest += "?";
                } else {
                    editRequest += "&";
                }
                editRequest += "contentId=" + URLEncoder.encode(expandedContentId, StandardCharsets.UTF_8);
                if (UtilValidate.isNotEmpty(expandedMapKey)) {
                    editRequest += "&mapKey=" + URLEncoder.encode(expandedMapKey, StandardCharsets.UTF_8);
                }
                RequestHandler rh = RequestHandler.from(request);
                urlString = rh.makeLink(request, response, editRequest, false, false, false);
            }

            if ("html".equals(screenStringRenderer.getRendererName())) {
                if (UtilValidate.isNotEmpty(urlString)) {
                    writer.append("<a href=\"" + UtilCodec.getEncoder("html").encode(urlString) + "\">" + editMode + "</a>");
                }
                writer.append("</div>");
            }
        }
    }
}

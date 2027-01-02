<!--
Licensed to the Apache Software Foundation (ASF) under one
or more contributor license agreements.  See the NOTICE file
distributed with this work for additional information
regarding copyright ownership.  The ASF licenses this file
to you under the Apache License, Version 2.0 (the
"License"); you may not use this file except in compliance
with the License.  You may obtain a copy of the License at

http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing,
software distributed under the License is distributed on an
"AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
KIND, either express or implied.  See the License for the
specific language governing permissions and limitations
under the License.
-->

# Upgrading the OFBiz applications

This file lists what you need to change in your configuration, custom code and data when you upgrade the OFBiz
applications to a new major release. Start with the framework notes in [../UPGRADING.md](../UPGRADING.md), which also
cover the environment. The application entity and field changes, with their migration services, are in
[datamodel/DATAMODEL_CHANGES.adoc](datamodel/DATAMODEL_CHANGES.adoc).

When a pull request changes or removes a public API of an application, add its entry here in the same pull request.

## Upgrading from 24.09 to the next major release (trunk)

### Removed integrations

These integrations were removed with their services, entities, seed data, properties, screens and requests. There is
no replacement in OFBiz; a project that still uses one has to keep its own copy.

| Integration | Pull request |
|---|---|
| Payment gateways: Authorize.Net, ClearCommerce, CyberSource, Eway, Orbital, PayPal, Payflow Pro, PCCharge, RiTA, SagePay, SecurePay, WorldPay | [#1371](https://github.com/apache/ofbiz-framework/pull/1371) |
| Shipping carriers: DHL, FedEx, UPS, USPS | [#1335](https://github.com/apache/ofbiz-framework/pull/1335), [#1377](https://github.com/apache/ofbiz-framework/pull/1377) |
| Taxware and ZIPsales tax | [#1380](https://github.com/apache/ofbiz-framework/pull/1380) |
| ValueLink gift cards | [#1149](https://github.com/apache/ofbiz-framework/pull/1149) |
| eBay seed data (`EBAY_SALES_CHANNEL`, `EXT_EBAY`, `PCCT_EBAY_ROOT`) | [#1493](https://github.com/apache/ofbiz-framework/pull/1493) |
| BIRT order report events | [#2476](https://github.com/apache/ofbiz-framework/pull/2476) |
| Work effort iCalendar publishing (`/iCalendar`), with the `WorkEffortIcalData` entity and the `ICAL_URL`, `ICAL_MEMBER` and `PUBLISH_PROPS` seed data | [OFBIZ-13816](https://issues.apache.org/jira/browse/OFBIZ-13816) |

### Services

* `productAvailabalityByFacility` and its request are removed, and the mini-lang file
  `component://order/minilang/order/OrderServices.xml` is replaced by Groovy
  ([#870](https://github.com/apache/ofbiz-framework/pull/870)).
* `findOrders` no longer takes `cardNumber`, since an encrypted field can't be searched by exact match
  ([#2055](https://github.com/apache/ofbiz-framework/pull/2055)).
* `createBOMAssoc` no longer returns `errorMessage` ([#1531](https://github.com/apache/ofbiz-framework/pull/1531)).
* `createCustomTimePeriod` no longer takes `organizationPartyId` (commit 281f31bed0,
  [OFBIZ-13418](https://issues.apache.org/jira/browse/OFBIZ-13418)).
* `timesheetUpdatePermission` is removed; use `timesheetPermissionCheck` instead
  ([#2599](https://github.com/apache/ofbiz-framework/pull/2599)).
* `createWorkEffortICalData`, `updateWorkEffortICalData`, `deleteWorkEffortICalData`, `workEffortICalendarPermission`,
  `getICalWorkEfforts` and `getPartyICalUrl` are removed with the iCalendar webapp
  ([OFBIZ-13816](https://issues.apache.org/jira/browse/OFBIZ-13816)).
* Email address verification works end to end ([OFBIZ-13858](https://issues.apache.org/jira/browse/OFBIZ-13858)).
  `createEmailAddressVerification` takes `partyId` and `contactMechId` and returns the `token`; only its SHA-256 is
  stored, and `EmailAddressVerification` is keyed by `partyId` and `contactMechId` instead of `emailAddress` (see Data
  below). `sendVerifyEmailAddressNotification`
  and the ECA that called it are replaced by `sendEmailAddressVerification` (`partyId`, `contactMechId`,
  `productStoreId`), which sends the store's `PRDS_EMAIL_VERIFY` email with a link to
  `/control/verifyEmailAddress?token=` in the webapp of the store's web site. `verifyEmailAddress` takes `token`,
  sets `PartyContactMech.verified` to Y and consumes the token; map a `verifyEmailAddress` request with
  `auth="false"` calling it in your store webapp. Changing an email address leaves the new `PartyContactMech`
  unverified. Custom `PRDS_EMAIL_VERIFY` body screens must use `parameters.token` instead of `parameters.verifyHash`.
  The Java method `ContactMechServices.createEmailAddressVerification` is removed. The `verified` flag of
  `PartyContactMech` can no longer be set through the contact mech create and update services: only
  `verifyEmailAddress` sets it, and a changed address starts unverified. `verified=Y` values stored before this
  change were never proven (they could be set freely), so projects that rely on the flag should clear them.
  `createEmailAddressVerification` and `sendEmailAddressVerification` need a logged-in owner of the address or the
  party contact mech permission (`partyContactMechPermissionCheck`), and the latter takes an optional `webSiteId`
  of the product store. It sends nothing when a verification for the same party and address was issued less than
  `email_verification.resend.minutes` ago (security.properties, default 5, 0 to disable), and it gives the body screen
  `storeName` and `partyName` besides `token`. The labels `PartyEmailAddressVerificationExpired` and
  `PartyRequiredFieldMissingVerifyHash` are removed.
* Portlets for employees are checked with the new `employeePermissionCheck` service of party, which passes for a party
  with the `EMPLOYEE` role or a user with `PORTALPAGE_ADMIN`, instead of `portalPermissionIsEmployee`, which the
  applications do not define. The `ListCustomerInvoices`, `ListCustRequests`, `ListCustomerOrders` and
  `ListCustReturns` portlets, which used `portalPermissionIsCustomer`, are removed with their screens and forms, as is
  the ordermgr `EditRequestCustomer` request
  ([OFBIZ-13825](https://issues.apache.org/jira/browse/OFBIZ-13825)).
* The content `LatestResponses`, `EditBlogImage`, `EditBlogText` and `RespondBlog` requests, which rendered screens of
  a plugin, are removed ([OFBIZ-13867](https://issues.apache.org/jira/browse/OFBIZ-13867)).
* The customer request emails link to `/control/ViewRequest?custRequestId=...` in the webapp of the web site the
  email is sent for, or else of the first web site of the request's product store, and leave the link out when there
  is none; map a `ViewRequest` request there ([OFBIZ-13825](https://issues.apache.org/jira/browse/OFBIZ-13825)).
* The keyword thesaurus services of the framework now check the common permission
  ([OFBIZ-13960](https://issues.apache.org/jira/browse/OFBIZ-13960)). The catalog requests call the new
  `createCatalogKeywordThesaurus` and `deleteCatalogKeywordThesaurus` services of product, which check the catalog
  permission: call these instead of `createKeywordThesaurus` and `deleteKeywordThesaurus` where a catalog user adds
  or removes entries.
* `sendMailFromTemplateSetting` no longer takes `partyIdTo` and needs `sendTo`
  ([OFBIZ-13960](https://issues.apache.org/jira/browse/OFBIZ-13960)). To send to a party, call the new
  `sendMailFromTemplateSettingToParty` service of party, which takes `partyIdTo` and looks up its email address when
  `sendTo` is not given, as the customer request ECAs of order now do.
* `createNote` of the framework no longer takes `partyId` or sets the `noteParty` of the note
  ([OFBIZ-13960](https://issues.apache.org/jira/browse/OFBIZ-13960)). Call the new `createNoteByParty` service of
  party instead, which sets it to the `partyId` given, or else to the party of the user, and returns it.
* `sendMfaSecurityNotification` now runs from an entity ECA of securityext on the creation of a
  `UserAuthenticationEvent` instead of being called by the framework
  ([OFBIZ-13960](https://issues.apache.org/jira/browse/OFBIZ-13960)), and checks
  `security.login.authFactor.notify.email.onLogin` itself. It takes the reason of the event as `reason`, as before.
* The new `createPartyUserLogin` service of party creates a user login for a party
  ([OFBIZ-13960](https://issues.apache.org/jira/browse/OFBIZ-13960)). It checks that the party is the user's own or
  that the user has `SECURITY_CREATE`, and sets the `partyId` of the login. `createUserLogin` of the framework made the
  same check only when the party already existed. The party profile and `createPersonAndUserLogin` call it: call it
  instead of `createUserLogin` where you pass a `partyId`.
* `updateUserLoginId` is now a service of party ([OFBIZ-13960](https://issues.apache.org/jira/browse/OFBIZ-13960)),
  with the same name and attributes. Its implementation moved from `LoginServices` of the framework to
  `PartyServices`.

### Custom code

* `EntityPermissionChecker` moves from `org.apache.ofbiz.entityext.permission` to
  `org.apache.ofbiz.content.permission` ([#1235](https://github.com/apache/ofbiz-framework/pull/1235)).
* `ShoppingCart`:
  * the contact mechanism methods allow several contact mechanisms per purpose and have new signatures (commit
    e67062a6ab, [OFBIZ-13199](https://issues.apache.org/jira/browse/OFBIZ-13199)).
  * `ensureItemsQuantity` is removed (commit 45f6a3e247,
    [OFBIZ-13318](https://issues.apache.org/jira/browse/OFBIZ-13318)).
* `CheckOutEvents.checkExternalCheckout` is removed: it only returned "paypal" for the PayflowPro gateway removed in
  [OFBIZ-13446](https://issues.apache.org/jira/browse/OFBIZ-13446), and "success" otherwise
  ([OFBIZ-13862](https://issues.apache.org/jira/browse/OFBIZ-13862)).
* `ProductConfigWrapper.ConfigItem` and `ConfigOption` are static nested classes with new constructors, and the
  `BOMNode` tree methods changed ([#2509](https://github.com/apache/ofbiz-framework/pull/2509)).
* Manufacturing:
  * `MrpServices.processBomComponent` takes a `facilityId` ([#1474](https://github.com/apache/ofbiz-framework/pull/1474)).
  * `ProposedOrder.calculateStartDate` changed ([#1427](https://github.com/apache/ofbiz-framework/pull/1427)).
  * `TechDataServices.dayStartCapacityAvailable` changed ([#896](https://github.com/apache/ofbiz-framework/pull/896)).
* The carrier and gateway classes listed under "Removed integrations" are gone, together with
  `ShipmentServices.quickScheduleShipmentRouteSegment`, the carrier parameters of `WeightPackageSession`,
  `UtilValidate.isValueLinkCard` and `CatalogWorker.getCatalogTopEbayCategoryId`.
* `OrderViewWebSecure.groovy` lets only the customer who created an order view it when the screen sets
  `customerOrderView` to Y, instead of when the webapp's dispatcher is named `ecommerce`; set it in the order
  screens of a customer facing web site ([OFBIZ-13867](https://issues.apache.org/jira/browse/OFBIZ-13867)).
* `ProductEvents.tellAFriend` no longer falls back to a default body screen; set `bodyScreenLocation` on the
  `PRDS_TELL_FRIEND` email setting of the product store
  ([OFBIZ-13867](https://issues.apache.org/jira/browse/OFBIZ-13867)).
* `ICalConverter`, `ICalRecurConverter`, `ICalWorker` and `ICalHandlerFactory` in
  `org.apache.ofbiz.workeffort.workeffort` are removed with the iCalendar webapp
  ([OFBIZ-13816](https://issues.apache.org/jira/browse/OFBIZ-13816)).
* Several web sites in one webapp, told apart by `WebSite.hostedPathAlias`, are still supported by the link building
  in `RequestHandler` and by the `cms` event, but no servlet filter that enables them ships any more. Such a webapp
  needs its own filter, mapped after the `ContextFilter`, that:
  * sets the `MULTI_SITE_ENABLED` servlet context attribute;
  * selects the `WebSite` whose `hostedPathAlias` matches the first path segment, or else the one with `isDefault`
    set to Y;
  * sets the `webSiteId` request and session attributes and the `displayMaintenancePage` session attribute;
  * wraps the request so that `getPathInfo` no longer contains the alias segment.

  The `ControlServlet` of that webapp must be mapped to `/*`
  ([OFBIZ-13819](https://issues.apache.org/jira/browse/OFBIZ-13819)).
* `checkPathAlias` moves from the framework's `UrlServletHelper` to
  `org.apache.ofbiz.content.webapp.WebSitePathAliasWorker`, and `SeoConfigUtil` from the framework's webapp component
  to `org.apache.ofbiz.product.category` ([OFBIZ-13960](https://issues.apache.org/jira/browse/OFBIZ-13960)).
  `SeoContextFilter` now checks the whole URI for FreeMarker markers itself, so the URIs listed in the
  `allowedURIsForFreemarkerInterpolation` security property are no longer exempted on SEO URIs.
* The parts of content and commonext that only the old help screens of the framework used are removed with them: the
  `lookupMenu` menu of `ContentMenus.xml`, `DisplayContentNav.ftl`, `ResolveRenderedDataResource.groovy`, the
  `helpTopic` and `pageAvail` fields of the commonext `CommonScreens.xml` and the `HELP_OFBizDocumentationSystem` data
  files. Help content stored in the database is not changed
  ([OFBIZ-13960](https://issues.apache.org/jira/browse/OFBIZ-13960)).
* The `content` and `sub-content` screen elements now belong to the content component
  ([OFBIZ-13960](https://issues.apache.org/jira/browse/OFBIZ-13960)), with the `widget-content.xsd` schema. Your
  screens keep rendering, but add `xmlns:content="http://ofbiz.apache.org/Widget-Content"` and its schema location to
  the `screens` element and write `<content:content>` and `<content:sub-content>`, or a validation error is logged.
  The unused `width`, `height` and `border` attributes are gone. The `...Ext` methods of `ContentWorker` and
  `DataResourceWorker` are removed: use the static methods `renderContentAsText`, `renderSubContentAsText`,
  `getCurrentContent` and `getMimeTypeId` of `ContentWorker`, `renderDataResourceAsText` of `DataResourceWorker` and
  `getWebSitePublishPoint` of `ContentManagementWorker`.
* The `forgotPassword` request moves from the framework's `common-controller.xml` to the commonext controller
  ([OFBIZ-13960](https://issues.apache.org/jira/browse/OFBIZ-13960)). The webapps that include
  `component://commonext/webapp/WEB-INF/controller.xml` keep the forgotten password page. To keep it, a custom webapp
  that includes only `common-controller.xml` has to include the commonext controller too, or define its own request.
* The `common-js` webapp of commonext, the `importIssuerProvision` service of securityext, with its
  `org.apache.ofbiz.securityext.cert.CertificateServices` class, and the `hostedPathAlias`, `isDefault` and
  `displayMaintenancePage` fields of the product extension of `WebSite` move to the framework
  ([OFBIZ-13960](https://issues.apache.org/jira/browse/OFBIZ-13960)). Update the framework together with the
  applications. The class is now `org.apache.ofbiz.security.cert.CertificateServices`; nothing else changes for users.
* Removed: the `viewShipmentLabel` request of the facility webapp
  ([OFBIZ-13960](https://issues.apache.org/jira/browse/OFBIZ-13960)), an HTTP copy of
  `viewShipmentPackageRouteSegLabelImage` kept for the shipping label template removed in
  [#1335](https://github.com/apache/ofbiz-framework/pull/1335). Use `viewShipmentPackageRouteSegLabelImage`.
* Removed: the `stream.buffersize` property of `content.properties` and its `SystemProperty` record
  ([OFBIZ-13960](https://issues.apache.org/jira/browse/OFBIZ-13960)). The framework never read the record, and now
  reads its own `http.stream.buffersize` from `general.properties`. If you changed the value, set the new property
  instead; you can delete the record from an existing database.

### Data

* `UserLoginHistory`, `Visit`, `Visitor` and `ServerHit` no longer have a `partyId` field
  ([OFBIZ-13960](https://issues.apache.org/jira/browse/OFBIZ-13960)): the party of a login is the `partyId` of its
  `UserLogin`. Query the new `VisitAndUserLogin` view for the party of a visit, and go through `UserLogin` for the
  others. The entity engine does not drop columns, so existing databases keep the old values.
* Run `migratePersonMaritalStatusType` to move `Person.maritalStatusEnumId`, now `oldMaritalStatusEnumId`, to the
  new `MaritalStatusType` ([OFBIZ-13329](https://issues.apache.org/jira/browse/OFBIZ-13329)). The `MARITAL_STATUS`
  enumerations are removed.
* `EmailAddressVerification` is keyed by `partyId` and `contactMechId` instead of `emailAddress`, so that parties
  sharing an address each get their own verification
  ([OFBIZ-13948](https://issues.apache.org/jira/browse/OFBIZ-13948)). The entity engine does not change the primary key
  of an existing table: once the server has started with the new data model, run `migrateEmailAddressVerification`
  (needs `ENTITY_MAINT`) to rebuild the table. It keeps the pending verifications issued for a party contact mech that
  have not expired and drops the others, which 24.09 issued without a party and could not be used anyway; users whose
  pending verification is dropped have to request a new one. Until it runs, a verification for an address that another party already has a
  pending verification for fails with a primary key error.
* `FinAccount.finAccountCode` is no longer encrypted. Run `decryptFinAccountCodes` to turn the existing values back
  into plain text ([#2055](https://github.com/apache/ofbiz-framework/pull/2055)).
* The `BLOG_TPL_TOPLEFT` and `BLOG_TPL_TOPCENTER` data resources render
  `component://content/widget/forum/BlogTemplates.xml`. Load the seed data again, or update their `objectInfo`, so that
  existing blog entries keep rendering ([OFBIZ-13870](https://issues.apache.org/jira/browse/OFBIZ-13870)).
* The tables of the removed entities are not dropped. Drop them once you no longer need their data; the list is in
  [datamodel/DATAMODEL_CHANGES.adoc](datamodel/DATAMODEL_CHANGES.adoc).

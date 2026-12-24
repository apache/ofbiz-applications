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
 */
package org.apache.ofbiz.accounting.accounting

import java.sql.Timestamp
import org.apache.ofbiz.base.util.UtilDateTime
import org.apache.ofbiz.entity.GenericValue
import org.apache.ofbiz.entity.transaction.TransactionUtil
import org.apache.ofbiz.service.ServiceUtil
import org.apache.ofbiz.testtools.JunitJupiterTest
import org.apache.ofbiz.testtools.JupiterTestHelper
import org.junit.jupiter.api.Test

@JunitJupiterTest
class InventoryPostingBalanceTests implements JupiterTestHelper {

    @Test
    void testInventoryCostChangeBalance() {
        boolean began = TransactionUtil.begin()
        assert began
        try {
            Map fixture = createFixture()
            delegator.create('InventoryItemDetail', [inventoryItemId: fixture.inventoryId, inventoryItemDetailSeqId: '00001',
                    effectiveDate: Timestamp.valueOf('2001-01-01 00:00:00'), unitCost: 13.00G])
            delegator.create('InventoryItemDetail', [inventoryItemId: fixture.inventoryId, inventoryItemDetailSeqId: '00002',
                    effectiveDate: Timestamp.valueOf('2002-01-01 00:00:00'), unitCost: 9.00G])
            Map result = dispatcher.runSync('createAcctgTransForInventoryItemCostChange', [userLogin: userLogin,
                    inventoryItemId: fixture.inventoryId, inventoryItemDetailSeqId: '00002'])
            List<GenericValue> entries = entries(result, 'INVENTORY', 2)
            assertEntry(entries, fixture.owner, 'D', 'INV_ADJ_VAL', 20.00G, fixture.product)
            assertEntry(entries, fixture.owner, 'C', 'INVENTORY_ACCOUNT', 20.00G, fixture.product)
            assertBalanced(entries)
        } finally {
            TransactionUtil.rollback(began, 'Discard inventory cost change fixture', null)
        }
    }

    @Test
    void testInventoryOwnerChangeBalance() {
        boolean began = TransactionUtil.begin()
        assert began
        try {
            Map fixture = createFixture()
            String oldOwner = createOrganization()
            Map result = dispatcher.runSync('createAcctgTransForInventoryItemOwnerChange', [userLogin: userLogin,
                    inventoryItemId: fixture.inventoryId, oldOwnerPartyId: oldOwner])
            List<GenericValue> entries = entries(result, 'INVENTORY', 4)
            [oldOwner, fixture.owner].each { owner ->
                assertEntry(entries, owner, 'D', 'INVENTORY_ACCOUNT', 45.00G, fixture.product)
                assertEntry(entries, owner, 'C', 'INVENTORY_XFER_IN', 45.00G, fixture.product)
                assertBalanced(entries.findAll { it.organizationPartyId == owner })
            }
            assertBalanced(entries)
        } finally {
            TransactionUtil.rollback(began, 'Discard inventory owner change fixture', null)
        }
    }

    @Test
    void testCanceledSalesShipmentIssuanceBalance() {
        boolean began = TransactionUtil.begin()
        assert began
        try {
            Map fixture = createFixture()
            delegator.create('ProductAverageCost', [productAverageCostTypeId: 'SIMPLE_AVG_COST', organizationPartyId: fixture.owner,
                    productId: fixture.product, facilityId: fixture.facility,
                    fromDate: Timestamp.valueOf('2001-01-01 00:00:00'), averageCost: 13.00G])
            String issuanceId = delegator.getNextSeqId('ItemIssuance')
            delegator.create('ItemIssuance', [itemIssuanceId: issuanceId, inventoryItemId: fixture.inventoryId,
                    issuedDateTime: UtilDateTime.nowTimestamp(), quantity: 3.0G])
            Map result = dispatcher.runSync('createAcctgTransForCanceledSalesShipmentIssuance', [userLogin: userLogin,
                    itemIssuanceId: issuanceId, canceledQuantity: 2.0G])
            List<GenericValue> entries = entries(result, 'SALES_SHIPMENT', 2)
            assertEntry(entries, fixture.owner, 'D', 'INVENTORY_ACCOUNT', 26.00G, fixture.product)
            assertEntry(entries, fixture.owner, 'C', 'COGS_ACCOUNT', 26.00G, fixture.product)
            assertBalanced(entries)
        } finally {
            TransactionUtil.rollback(began, 'Discard canceled shipment fixture', null)
        }
    }

    private Map createFixture() {
        String owner = createOrganization()
        String product = delegator.getNextSeqId('Product')
        String facility = delegator.getNextSeqId('Facility')
        String inventoryId = delegator.getNextSeqId('InventoryItem')
        delegator.create('Product', [productId: product, productTypeId: 'FINISHED_GOOD', internalName: product])
        delegator.create('Facility', [facilityId: facility, facilityTypeId: 'WAREHOUSE', ownerPartyId: owner])
        delegator.create('InventoryItem', [inventoryItemId: inventoryId, inventoryItemTypeId: 'NON_SERIAL_INV_ITEM',
                productId: product, facilityId: facility, ownerPartyId: owner, unitCost: 9.00G,
                quantityOnHandTotal: 5.0G, currencyUomId: 'USD'])
        [owner: owner, product: product, facility: facility, inventoryId: inventoryId]
    }

    private String createOrganization() {
        String id = delegator.getNextSeqId('Party')
        delegator.create('Party', [partyId: id, partyTypeId: 'PARTY_GROUP'])
        delegator.create('PartyRole', [partyId: id, roleTypeId: 'INTERNAL_ORGANIZATIO'])
        delegator.create('PartyAcctgPreference', [partyId: id, cogsMethodId: 'COGS_AVG_COST',
                enableAccounting: 'Y', baseCurrencyUomId: 'USD'])
        delegator.create('CustomTimePeriod', [customTimePeriodId: delegator.getNextSeqId('CustomTimePeriod'),
                organizationPartyId: id, periodTypeId: 'FISCAL_YEAR', fromDate: java.sql.Date.valueOf('2000-01-01'),
                thruDate: java.sql.Date.valueOf('2099-12-31'), isClosed: 'N'])
        ['140000', '500000'].each { account ->
            delegator.create('GlAccountOrganization', [organizationPartyId: id, glAccountId: account,
                    fromDate: Timestamp.valueOf('2000-01-01 00:00:00')])
        }
        ['INVENTORY_ACCOUNT': '140000', 'COGS_ACCOUNT': '500000', 'INV_ADJ_VAL': '500000',
         'INVENTORY_XFER_IN': '500000'].each { type, account ->
            delegator.create('GlAccountTypeDefault', [organizationPartyId: id, glAccountTypeId: type, glAccountId: account])
        }
        id
    }

    private List<GenericValue> entries(Map result, String type, int count) {
        assert ServiceUtil.isSuccess(result): result
        assert result.acctgTransId
        GenericValue transaction = from('AcctgTrans').where('acctgTransId', result.acctgTransId).queryOne()
        assert transaction.acctgTransTypeId == type
        assert transaction.glFiscalTypeId == 'ACTUAL'
        List<GenericValue> entries = from('AcctgTransEntry').where('acctgTransId', result.acctgTransId).queryList()
        assert entries.size() == count
        entries
    }

    private void assertEntry(List<GenericValue> entries, String owner, String flag, String type, BigDecimal amount, String product) {
        List<GenericValue> matching = entries.findAll { it.organizationPartyId == owner && it.debitCreditFlag == flag && it.glAccountTypeId == type }
        assert matching.size() == 1
        assert matching[0].origAmount == amount
        assert matching[0].origCurrencyUomId == 'USD'
        assert matching[0].productId == product
        assert matching[0].glAccountId
    }

    private void assertBalanced(List<GenericValue> entries) {
        BigDecimal debits = entries.findAll { it.debitCreditFlag == 'D' }.sum(0G) { it.origAmount } as BigDecimal
        BigDecimal credits = entries.findAll { it.debitCreditFlag == 'C' }.sum(0G) { it.origAmount } as BigDecimal
        assert debits > 0G
        assert debits == credits
    }

}

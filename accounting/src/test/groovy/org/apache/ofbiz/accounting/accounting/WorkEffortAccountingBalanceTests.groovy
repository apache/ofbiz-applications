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

import org.apache.ofbiz.base.util.UtilDateTime
import org.apache.ofbiz.entity.GenericValue
import org.apache.ofbiz.entity.transaction.TransactionUtil
import org.apache.ofbiz.service.ServiceUtil
import org.apache.ofbiz.testtools.JunitJupiterTest
import org.apache.ofbiz.testtools.JupiterTestHelper
import org.junit.jupiter.api.Test

@JunitJupiterTest
class WorkEffortAccountingBalanceTests implements JupiterTestHelper {

    @Test
    void testWorkEffortIssuanceBalance() {
        withFixture { f ->
            delegator.create('WorkEffortInventoryAssign', [workEffortId: f.workEffortId,
                    inventoryItemId: f.inventoryItemId, quantity: 3.0G])
            Map result = dispatcher.runSync('createAcctgTransForWorkEffortIssuance', [userLogin: f.login,
                    workEffortId: f.workEffortId, inventoryItemId: f.inventoryItemId, quantity: 3.0G])
            assertBalance(result, 'INVENTORY', 'workEffortId', f.workEffortId, 'WIP_INVENTORY', 'RAWMAT_INVENTORY', 27.0G)
        }
    }

    @Test
    void testWorkEffortInventoryProducedBalance() {
        withFixture { f ->
            delegator.create('WorkEffortInventoryProduced', [workEffortId: f.workEffortId, inventoryItemId: f.inventoryItemId])
            Map result = dispatcher.runSync('createAcctgTransForWorkEffortInventoryProduced', [userLogin: f.login,
                    workEffortId: f.workEffortId, inventoryItemId: f.inventoryItemId])
            assertBalance(result, 'INVENTORY', 'workEffortId', f.workEffortId, 'INVENTORY_ACCOUNT', 'WIP_INVENTORY', 36.0G)
        }
    }

    @Test
    void testWorkEffortCostBalance() {
        withFixture { f ->
            String calcId = delegator.getNextSeqId('CostComponentCalc')
            String costId = delegator.getNextSeqId('CostComponent')
            delegator.create('CostComponentCalc', [costComponentCalcId: calcId, costGlAccountTypeId: 'OPERATING_EXPENSE'])
            delegator.create('CostComponent', [costComponentId: costId, costComponentCalcId: calcId,
                    workEffortId: f.workEffortId, cost: 23.0G, costUomId: 'USD'])
            Map result = dispatcher.runSync('createAcctgTransForWorkEffortCost', [userLogin: f.login,
                    workEffortId: f.workEffortId, costComponentId: costId])
            assertBalance(result, 'MANUFACTURING', 'workEffortId', f.workEffortId, 'WIP_INVENTORY', 'OPERATING_EXPENSE', 23.0G)
        }
    }

    @Test
    void testFixedAssetMaintIssuanceBalance() {
        withFixture { f ->
            String fixedAssetId = delegator.getNextSeqId('FixedAsset')
            String issuanceId = delegator.getNextSeqId('ItemIssuance')
            delegator.create('FixedAsset', [fixedAssetId: fixedAssetId])
            delegator.create('ItemIssuance', [itemIssuanceId: issuanceId, inventoryItemId: f.inventoryItemId,
                    fixedAssetId: fixedAssetId, issuedDateTime: UtilDateTime.nowTimestamp(), quantity: 2.0G])
            Map result = dispatcher.runSync('createAcctgTransForFixedAssetMaintIssuance',
                    [userLogin: f.login, itemIssuanceId: issuanceId])
            assertBalance(result, 'INVENTORY', 'fixedAssetId', fixedAssetId, 'FIXED_ASSET_MAINT', 'INVENTORY_ACCOUNT', 18.0G)
        }
    }

    private void withFixture(Closure test) {
        boolean began = TransactionUtil.begin()
        assert began
        try {
            GenericValue login = from('UserLogin').where('userLoginId', 'system').queryOne()
            assert login
            String productId = delegator.getNextSeqId('Product')
            String facilityId = delegator.getNextSeqId('Facility')
            String workEffortId = delegator.getNextSeqId('WorkEffort')
            String inventoryItemId = delegator.getNextSeqId('InventoryItem')
            delegator.create('Product', [productId: productId])
            delegator.create('Facility', [facilityId: facilityId, ownerPartyId: 'Company'])
            delegator.create('WorkEffort', [workEffortId: workEffortId, facilityId: facilityId])
            delegator.create('InventoryItem', [inventoryItemId: inventoryItemId, inventoryItemTypeId: 'NON_SERIAL_INV_ITEM',
                    productId: productId, ownerPartyId: 'Company', currencyUomId: 'USD', unitCost: 9.0G,
                    quantityOnHandTotal: 4.0G])
            test([login: login, workEffortId: workEffortId, inventoryItemId: inventoryItemId])
        } finally {
            TransactionUtil.rollback(began, 'Discard accounting balance fixture', null)
        }
    }

    private void assertBalance(Map result, String type, String referenceField, String referenceId,
                               String debitType, String creditType, BigDecimal expected) {
        assert ServiceUtil.isSuccess(result): result
        assert result.acctgTransId
        GenericValue header = from('AcctgTrans').where('acctgTransId', result.acctgTransId).queryOne()
        assert header
        assert header.acctgTransTypeId == type
        assert header.glFiscalTypeId == 'ACTUAL'
        assert header[referenceField] == referenceId
        List<GenericValue> entries = from('AcctgTransEntry').where('acctgTransId', result.acctgTransId).queryList()
        assert entries.size() == 2
        GenericValue debit = entries.find { it.debitCreditFlag == 'D' }
        GenericValue credit = entries.find { it.debitCreditFlag == 'C' }
        assert debit && credit
        assert debit.glAccountTypeId == debitType
        assert credit.glAccountTypeId == creditType
        assert debit.origAmount == expected
        assert credit.origAmount == expected
        assert debit.origAmount == credit.origAmount
        assert debit.origCurrencyUomId == 'USD'
        assert credit.origCurrencyUomId == 'USD'
        assert debit.organizationPartyId == 'Company'
        assert credit.organizationPartyId == 'Company'
    }

}

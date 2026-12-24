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

import org.apache.ofbiz.entity.GenericValue
import org.apache.ofbiz.entity.transaction.TransactionUtil
import org.apache.ofbiz.service.ServiceUtil
import org.apache.ofbiz.testtools.JunitJupiterTest
import org.apache.ofbiz.testtools.JupiterTestHelper
import org.junit.jupiter.api.Test

@JunitJupiterTest
class PhysicalInventoryVarianceTests implements JupiterTestHelper {

    @Test
    void testCreateAcctgTransForPhysicalInventoryVariance() {
        boolean began = TransactionUtil.begin()
        assert began
        try {
            GenericValue login = from('UserLogin').where('userLoginId', 'system').queryOne()
            assert login
            if (!from('Product').where('productId', 'GZ-2644').queryOne()) {
                delegator.create('Product', [productId: 'GZ-2644'])
            }
            GenericValue varianceAccount = from('VarianceReasonGlAccount')
                    .where('organizationPartyId', 'Company', 'varianceReasonId', 'VAR_LOST').queryOne()
            assert varianceAccount?.glAccountId
            String inventoryItemId = delegator.getNextSeqId('InventoryItem')
            delegator.create('InventoryItem', [inventoryItemId: inventoryItemId, inventoryItemTypeId: 'NON_SERIAL_INV_ITEM',
                    productId: 'GZ-2644', ownerPartyId: 'Company', currencyUomId: 'USD', unitCost: 9.0G])

            Map physicalInventory = dispatcher.runSync('createPhysicalInventory', [userLogin: login])
            assert ServiceUtil.isSuccess(physicalInventory): physicalInventory
            String physicalInventoryId = physicalInventory.physicalInventoryId
            assert physicalInventoryId
            Map variance = dispatcher.runSync('createInventoryItemVariance', [userLogin: login, inventoryItemId: inventoryItemId,
                    physicalInventoryId: physicalInventoryId, varianceReasonId: 'VAR_LOST', quantityOnHandVar: 4.0G])
            assert ServiceUtil.isSuccess(variance): variance
            Map result = dispatcher.runSync('createAcctgTransForPhysicalInventoryVariance',
                    [userLogin: login, physicalInventoryId: physicalInventoryId])
            assert ServiceUtil.isSuccess(result): result
            assert result.acctgTransId

            GenericValue acctgTrans = from('AcctgTrans').where('acctgTransId', result.acctgTransId).queryOne()
            assert acctgTrans
            assert acctgTrans.acctgTransTypeId == 'ITEM_VARIANCE'
            assert acctgTrans.glFiscalTypeId == 'ACTUAL'
            assert acctgTrans.physicalInventoryId == physicalInventoryId
            List<GenericValue> credits = from('AcctgTransEntry')
                    .where('acctgTransId', result.acctgTransId, 'debitCreditFlag', 'C').queryList()
            List<GenericValue> debits = from('AcctgTransEntry')
                    .where('acctgTransId', result.acctgTransId, 'debitCreditFlag', 'D').queryList()
            assert credits
            assert debits
            GenericValue credit = credits[0]
            GenericValue debit = debits[0]
            assert credit.glAccountTypeId == 'INV_ADJ_VAL'
            assert credit.glAccountId == varianceAccount.glAccountId
            assert debit.glAccountTypeId == 'INVENTORY_ACCOUNT'
            assert debit.glAccountId
            assert credit.origAmount == 36G
            assert debit.origAmount == 36G
            assert credit.origCurrencyUomId == 'USD'
            assert debit.origCurrencyUomId == 'USD'
            assert credit.productId == 'GZ-2644'
            assert debit.productId == 'GZ-2644'
        } finally {
            TransactionUtil.rollback(began, 'Discard physical inventory variance fixture', null)
        }
    }

}

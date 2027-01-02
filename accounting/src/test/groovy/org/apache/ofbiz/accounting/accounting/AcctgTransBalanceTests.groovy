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
class AcctgTransBalanceTests implements JupiterTestHelper {

    @Test
    void testQuickCreateAndCopyBalances() {
        boolean began = TransactionUtil.begin()
        assert began
        try {
            Map result = dispatcher.runSync('quickCreateAcctgTransAndEntries', [userLogin: userLogin,
                    acctgTransTypeId: 'CREDIT_MEMO', glFiscalTypeId: 'ACTUAL', organizationPartyId: 'Company',
                    debitGlAccountId: '111100', creditGlAccountId: '112000', amount: 25.50G, currencyUomId: 'USD'])
            assert ServiceUtil.isSuccess(result): result
            assert result.acctgTransId
            assertEntries(result.acctgTransId, '111100', '112000', 25.50G, 25.50G)

            ['N', 'Y'].each { String revert ->
                Map copy = dispatcher.runSync('copyAcctgTransAndEntries', [userLogin: userLogin,
                        fromAcctgTransId: result.acctgTransId, revert: revert])
                assert ServiceUtil.isSuccess(copy): copy
                assert copy.acctgTransId && copy.acctgTransId != result.acctgTransId
                assertEntries(copy.acctgTransId, revert == 'Y' ? '112000' : '111100',
                        revert == 'Y' ? '111100' : '112000', 25.50G, 25.50G)
            }
        } finally {
            TransactionUtil.rollback(began, 'Discard accounting balance fixture', null)
        }
    }

    @Test
    void testCreateEntriesPreservesBalancedAndUnbalancedAmounts() {
        boolean began = TransactionUtil.begin()
        assert began
        try {
            [12.50G, 10.00G].each { BigDecimal creditAmount ->
                List entries = [
                    delegator.makeValue('AcctgTransEntry', [organizationPartyId: 'Company', glAccountId: '111100',
                            debitCreditFlag: 'D', acctgTransEntryTypeId: '_NA_', amount: 12.50G, currencyUomId: 'USD']),
                    delegator.makeValue('AcctgTransEntry', [organizationPartyId: 'Company', glAccountId: '112000',
                            debitCreditFlag: 'C', acctgTransEntryTypeId: '_NA_', amount: creditAmount, currencyUomId: 'USD'])
                ]
                Map result = dispatcher.runSync('createAcctgTransAndEntries', [userLogin: userLogin,
                        acctgTransTypeId: 'CREDIT_MEMO', glFiscalTypeId: 'ACTUAL', acctgTransEntries: entries])
                assert ServiceUtil.isSuccess(result): result
                assert result.acctgTransId
                assertEntries(result.acctgTransId, '111100', '112000', 12.50G, creditAmount)
            }
        } finally {
            TransactionUtil.rollback(began, 'Discard accounting balance fixture', null)
        }
    }

    @Test
    void testCreateEntriesWithInvoiceItemTypes() {
        boolean began = TransactionUtil.begin()
        assert began
        try {
            String invoiceId = delegator.getNextSeqId('Invoice')
            delegator.create('Invoice', [invoiceId: invoiceId, invoiceTypeId: 'PURCHASE_INVOICE',
                    partyIdFrom: 'DemoCustomer', partyId: 'Company', statusId: 'INVOICE_IN_PROCESS',
                    invoiceDate: UtilDateTime.nowTimestamp(), currencyUomId: 'USD'])
            ['PINV_FXASTPRD_ITEM': '111100', 'PINV_DPROD_ITEM': '112000'].each { String type, String account ->
                delegator.createOrStore(delegator.makeValue('InvoiceItemTypeGlAccount', [invoiceItemTypeId: type,
                        organizationPartyId: 'Company', glAccountId: account]))
            }
            List entries = [
                [organizationPartyId: 'Company', invoiceItemTypeId: 'PINV_FXASTPRD_ITEM', debitCreditFlag: 'D',
                        acctgTransEntryTypeId: '_NA_', amount: 10.00G, currencyUomId: 'USD'],
                [organizationPartyId: 'Company', invoiceItemTypeId: 'PINV_DPROD_ITEM', debitCreditFlag: 'D',
                        acctgTransEntryTypeId: '_NA_', amount: 20.00G, currencyUomId: 'USD'],
                [organizationPartyId: 'Company', invoiceItemTypeId: 'PINV_DPROD_ITEM', glAccountId: '111100', debitCreditFlag: 'D',
                        acctgTransEntryTypeId: '_NA_', amount: 30.00G, currencyUomId: 'USD'],
                delegator.makeValue('AcctgTransEntry', [organizationPartyId: 'Company', glAccountTypeId: 'ACCOUNTS_RECEIVABLE',
                        debitCreditFlag: 'C', acctgTransEntryTypeId: '_NA_', amount: 60.00G, currencyUomId: 'USD'])
            ]
            Map result = dispatcher.runSync('createAcctgTransAndEntries', [userLogin: userLogin, invoiceId: invoiceId,
                    acctgTransTypeId: 'PURCHASE_INVOICE', glFiscalTypeId: 'ACTUAL', acctgTransEntries: entries])
            assert ServiceUtil.isSuccess(result): result
            assert result.acctgTransId
            List<GenericValue> saved = from('AcctgTransEntry').where('acctgTransId', result.acctgTransId).queryList()
            assert saved.size() == 4
            assert saved.find { it.amount == 10.00G && it.glAccountId == '111100' && it.debitCreditFlag == 'D' }
            assert saved.find { it.amount == 20.00G && it.glAccountId == '112000' && it.debitCreditFlag == 'D' }
            assert saved.find { it.amount == 30.00G && it.glAccountId == '111100' && it.debitCreditFlag == 'D' }
            assert saved.find { it.amount == 60.00G && it.glAccountId == '120000' && it.debitCreditFlag == 'C' }
        } finally {
            TransactionUtil.rollback(began, 'Discard invoice item accounting fixture', null)
        }
    }

    private void assertEntries(String id, String debitAccount, String creditAccount, BigDecimal debitAmount, BigDecimal creditAmount) {
        List<GenericValue> entries = from('AcctgTransEntry').where('acctgTransId', id).queryList()
        assert entries.size() == 2
        GenericValue debit = entries.find { it.debitCreditFlag == 'D' }
        GenericValue credit = entries.find { it.debitCreditFlag == 'C' }
        assert debit && credit
        assert debit.glAccountId == debitAccount && credit.glAccountId == creditAccount
        assert debit.amount == debitAmount && credit.amount == creditAmount
        Map balance = dispatcher.runSync('calculateAcctgTransTrialBalance', [userLogin: userLogin, acctgTransId: id])
        assert ServiceUtil.isSuccess(balance): balance
        assert balance.debitTotal == debitAmount
        assert balance.creditTotal == creditAmount
        assert balance.debitCreditDifference == debitAmount - creditAmount
    }

}

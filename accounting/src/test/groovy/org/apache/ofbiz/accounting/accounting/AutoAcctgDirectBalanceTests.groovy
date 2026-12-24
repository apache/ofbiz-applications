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
class AutoAcctgDirectBalanceTests implements JupiterTestHelper {

    @Test
    void testCustomerReturnInvoiceBalance() {
        boolean began = TransactionUtil.begin()
        assert began
        try {
            String invoiceId = delegator.getNextSeqId('Invoice')
            delegator.create('Invoice', [invoiceId: invoiceId, invoiceTypeId: 'CUST_RTN_INVOICE',
                    partyIdFrom: 'DemoCustomer', partyId: 'Company', statusId: 'INVOICE_IN_PROCESS',
                    invoiceDate: UtilDateTime.nowTimestamp(), currencyUomId: 'USD'])
            delegator.create('InvoiceItem', [invoiceId: invoiceId, invoiceItemSeqId: '00001',
                    invoiceItemTypeId: 'INV_PROD_ITEM', quantity: 2.0G, amount: 10.00G])
            delegator.create('InvoiceItem', [invoiceId: invoiceId, invoiceItemSeqId: '00002',
                    invoiceItemTypeId: 'INV_SALES_TAX', amount: 3.00G])

            Map result = dispatcher.runSync('createAcctgTransForCustomerReturnInvoice', [invoiceId: invoiceId, userLogin: userLogin])
            List<GenericValue> entries = entriesFor(result)
            assertTotals(entries, 23.00G)
            assert entries.find { it.debitCreditFlag == 'C' && it.glAccountTypeId == 'ACCOUNTS_RECEIVABLE' && it.amount == 23.00G }
            assert entries.find { it.debitCreditFlag == 'D' && it.amount == 20.00G }
            assert entries.find { it.debitCreditFlag == 'D' && it.glAccountTypeId == 'TAX_ACCOUNT' && it.amount == 3.00G }
        } finally {
            TransactionUtil.rollback(began, 'Discard direct accounting test fixture', null)
        }
    }

    @Test
    void testReceiptApplicationBalance() {
        verifyPaymentApplication(false)
    }

    @Test
    void testCustomerRefundApplicationBalance() {
        verifyPaymentApplication(true)
    }

    private void verifyPaymentApplication(boolean refund) {
        boolean began = TransactionUtil.begin()
        assert began
        try {
            String paymentId = delegator.getNextSeqId('Payment')
            String applicationId = delegator.getNextSeqId('PaymentApplication')
            delegator.create('Payment', [paymentId: paymentId, paymentTypeId: refund ? 'CUSTOMER_REFUND' : 'CUSTOMER_PAYMENT',
                    partyIdFrom: refund ? 'Company' : 'DemoCustomer', partyIdTo: refund ? 'DemoCustomer' : 'Company',
                    statusId: 'PMNT_CONFIRMED', effectiveDate: UtilDateTime.nowTimestamp(), amount: 25.00G, currencyUomId: 'USD'])
            delegator.create('PaymentApplication', [paymentApplicationId: applicationId, paymentId: paymentId, amountApplied: 17.50G])

            String service = refund ? 'createAcctgTransAndEntriesForCustomerRefundPaymentApplication' :
                    'createAcctgTransAndEntriesForPaymentApplication'
            Map result = dispatcher.runSync(service, [paymentApplicationId: applicationId, userLogin: userLogin])
            List<GenericValue> entries = entriesFor(result)
            assert entries.size() == 2
            assertTotals(entries, 17.50G)
            assert entries.find { it.debitCreditFlag == (refund ? 'D' : 'C') && it.glAccountTypeId == 'ACCOUNTS_RECEIVABLE' }
            assert entries.find {
                it.debitCreditFlag == (refund ? 'C' : 'D') &&
                        it.glAccountTypeId == (refund ? 'CUSTOMER_CREDIT' : 'ACCREC_UNAPPLIED')
            }
        } finally {
            TransactionUtil.rollback(began, 'Discard direct accounting test fixture', null)
        }
    }

    private List<GenericValue> entriesFor(Map result) {
        assert ServiceUtil.isSuccess(result): result
        assert result.acctgTransId: result
        List<GenericValue> entries = from('AcctgTransEntry').where('acctgTransId', result.acctgTransId).queryList()
        assert entries
        return entries
    }

    private void assertTotals(List<GenericValue> entries, BigDecimal expected) {
        assert entries.every { it.debitCreditFlag in ['D', 'C'] }
        BigDecimal debit = entries.findAll { it.debitCreditFlag == 'D' }.sum(0.0G) { it.amount ?: 0.0G }
        BigDecimal credit = entries.findAll { it.debitCreditFlag == 'C' }.sum(0.0G) { it.amount ?: 0.0G }
        assert debit == expected
        assert credit == expected
    }

}

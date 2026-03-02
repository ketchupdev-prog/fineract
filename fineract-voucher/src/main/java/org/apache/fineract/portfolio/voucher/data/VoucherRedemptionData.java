/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.fineract.portfolio.voucher.data;

import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Data;

/**
 * VoucherRedemptionData
 *
 * Purpose: DTO for voucher redemption audit trail (VoucherRedemption entity).
 * Location: fineract-voucher/src/main/java/org/apache/fineract/portfolio/voucher/data/VoucherRedemptionData.java
 * Used when returning list of redemptions for a voucher (e.g. GET /v1/vouchers/{id}/redemptions).
 */
@Data
public class VoucherRedemptionData {
    private Long id;
    private Long voucherId;
    private Integer redemptionMethod;  // WALLET(1), CASH_OUT(2), BANK_TRANSFER(3), MERCHANT(4)
    private BigDecimal amount;
    private LocalDate redemptionDate;
    private Long transactionId;
    private Boolean trustAccountDebited;
    private Long merchantId;
}

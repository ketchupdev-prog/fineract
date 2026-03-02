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
package org.apache.fineract.portfolio.voucher.service;

import java.time.LocalDate;
import java.util.List;
import org.apache.fineract.portfolio.voucher.data.VoucherData;
import org.apache.fineract.portfolio.voucher.data.VoucherRedemptionData;

/**
 * VoucherReadPlatformService
 *
 * Purpose: Read operations for vouchers (single, by external ID, list, redemptions).
 * Location: fineract-voucher/src/main/java/org/apache/fineract/portfolio/voucher/service/VoucherReadPlatformService.java
 */
public interface VoucherReadPlatformService {

    VoucherData retrieveOne(Long voucherId);

    VoucherData retrieveByExternalId(String externalId);

    List<VoucherData> retrieveAll(Long clientId, Integer status, LocalDate expiryDate, Integer offset, Integer limit);

    List<VoucherRedemptionData> retrieveRedemptions(Long voucherId);
}

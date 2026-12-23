package com.biharibazaar.api.pricing.service;

import com.biharibazaar.api.common.error.ApiException;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.pricing.domain.Coupon;
import com.biharibazaar.api.pricing.domain.CouponRedemption;
import com.biharibazaar.api.pricing.repository.CouponRedemptionRepository;
import com.biharibazaar.api.pricing.repository.CouponRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY, noRollbackFor = ApiException.class)
public class CouponServiceImpl implements CouponService {

    private final CouponRepository couponRepository;
    private final CouponRedemptionRepository redemptionRepository;
    private final CustomerOrderHistory orderHistory;
    private final Clock clock;
    private final java.util.List<CouponAudience> audiences;

    @Override
    public CouponDiscount evaluate(String code, Long userId, List<PricingLine> lines, List<Money> priorDiscounts,
                                   boolean lock) {
        String normalized = normalize(code);
        Coupon coupon = (lock ? couponRepository.findByCodeForUpdate(normalized) : couponRepository.findByCode(normalized))
                .filter(found -> found.isLive(Instant.now(clock)))
                .orElseThrow(() -> notApplicable("This coupon code is not valid."));
        if (coupon.getUsageLimitTotal() != null
                && redemptionRepository.countByCouponIdAndReleasedAtIsNull(coupon.getId()) >= coupon.getUsageLimitTotal()) {
            throw notApplicable("This coupon has been fully used.");
        }
        if (coupon.getUsageLimitPerUser() != null && redemptionRepository
                .countByCouponIdAndUserIdAndReleasedAtIsNull(coupon.getId(), userId) >= coupon.getUsageLimitPerUser()) {
            throw notApplicable("You have already used this coupon.");
        }
        if (coupon.isFirstOrderOnly() && orderHistory.hasOrders(userId)) {
            throw notApplicable("This coupon is only for your first order.");
        }
        if (!audiences.stream().allMatch(audience -> audience.allows(coupon.getId(), userId))) {
            throw notApplicable("This coupon is not available for your account.");
        }
        long[] remaining = IntStream.range(0, lines.size())
                .mapToLong(i -> lines.get(i).total().minus(priorDiscounts.get(i)).amountMinor()).toArray();
        Money goods = Money.ofMinor(Arrays.stream(remaining).sum(), coupon.getCurrency());
        if (goods.isLessThan(coupon.minOrderValue())) {
            throw notApplicable("This coupon needs an order of at least " + coupon.minOrderValue() + ".");
        }
        long[] eligible = IntStream.range(0, lines.size())
                .mapToLong(i -> coupon.appliesTo(lines.get(i).productId(), lines.get(i).categoryIds()) ? remaining[i] : 0)
                .toArray();
        Money eligibleTotal = Money.ofMinor(Arrays.stream(eligible).sum(), coupon.getCurrency());
        if (!eligibleTotal.isPositive()) {
            throw notApplicable("This coupon does not apply to the items in your cart.");
        }
        long[] shares = DiscountAllocator.allocate(coupon.discountOn(eligibleTotal).amountMinor(), eligible);
        return new CouponDiscount(coupon.getId(), coupon.getCode(),
                Arrays.stream(shares).mapToObj(share -> Money.ofMinor(share, coupon.getCurrency())).toList());
    }

    @Override
    public void redeem(Long couponId, Long userId, Long orderId, Money discount) {
        redemptionRepository.save(new CouponRedemption(couponId, userId, orderId, discount.amountMinor()));
    }

    @Override
    public void release(Long orderId) {
        redemptionRepository.findByOrderId(orderId).ifPresent(redemption -> redemption.release(Instant.now(clock)));
    }

    public static String normalize(String code) {
        return code.strip().toUpperCase(Locale.ROOT);
    }

    private static BusinessRuleException notApplicable(String reason) {
        return new BusinessRuleException(ErrorCode.COUPON_NOT_APPLICABLE, reason);
    }
}

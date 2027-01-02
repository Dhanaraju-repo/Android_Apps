package com.example.util

import com.example.model.PlanStatus
import com.example.model.SubscriptionPlan
import com.example.model.SubscriptionPlanModel

fun SubscriptionPlan.toSubscriptionPlanModel(appId: String = "ALL"): SubscriptionPlanModel {
    return SubscriptionPlanModel(
        id = id,
        appId = appId,
        name = name,
        price = price.toDouble(),
        promotionalPrice = originalPrice.takeIf { it > price }?.toDouble(),
        currencySymbol = currencySymbol.ifBlank { "₹" },
        duration = if (durationDays == 1) "24 Hours" else "${durationDays} Days",
        durationDays = durationDays,
        features = features,
        benefits = subtitle,
        introductoryOfferText = discountText.takeIf { it.isNotBlank() },
        isPopular = isBestValue,
        isActive = status == PlanStatus.ACTIVE
    )
}
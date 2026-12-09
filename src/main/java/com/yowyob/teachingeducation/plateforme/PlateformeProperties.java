package com.yowyob.teachingeducation.plateforme;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "teaching.plateforme")
public record PlateformeProperties(BigDecimal commissionPourcentDefaut, long seuilVersementXafDefaut) {
}

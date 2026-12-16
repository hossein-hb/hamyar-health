package ir.ArkByte.hamyar.doctor.config;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

class PricingPropertiesTest {

    @Test
    void defaultsAreTenThousandAndTenMillionToman() {
        PricingProperties properties = new PricingProperties();

        assertEquals(0, properties.getMinFeeToman().compareTo(new BigDecimal("10000")));
        assertEquals(0, properties.getMaxFeeToman().compareTo(new BigDecimal("10000000")));
    }

    @Test
    void propertiesCanOverrideBothLimits() {
        Map<String, String> values = Map.of(
                "hamyar.pricing.min-fee-toman", "20000",
                "hamyar.pricing.max-fee-toman", "5000000");
        PricingProperties bound = new Binder(new MapConfigurationPropertySource(values))
                .bind("hamyar.pricing", Bindable.of(PricingProperties.class))
                .get();

        assertEquals(0, bound.getMinFeeToman().compareTo(new BigDecimal("20000")));
        assertEquals(0, bound.getMaxFeeToman().compareTo(new BigDecimal("5000000")));
    }
}

package app.newstracker.gleif;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;

import app.newstracker.gleif.GleifClient.LeiRecord;

class LeiResolverTest {

    private final GleifClient gleif = mock(GleifClient.class);
    private final LeiResolver resolver = new LeiResolver(gleif);

    @Test
    void triesLongFormAndPicksIssuedOverDuplicate() {
        when(gleif.findByLegalName(anyString(), anyString())).thenReturn(List.of());
        when(gleif.findByLegalName("Vodafone Group Public Limited Company", "GB")).thenReturn(List.of(
                new LeiRecord("549300MSQV80HSATBG53", "VODAFONE GROUP PUBLIC LIMITED COMPANY", "01833679", "NULL", "DUPLICATE"),
                new LeiRecord("213800TB53ELEUKM7Q61", "VODAFONE GROUP PUBLIC LIMITED COMPANY", "01833679", "ACTIVE", "ISSUED")));

        assertThat(resolver.resolve("Vodafone Group PLC", "GB"))
                .hasValueSatisfying(r -> assertThat(r.lei()).isEqualTo("213800TB53ELEUKM7Q61"));
    }

    @Test
    void nameVariantsSwapPlcAndLongForm() {
        assertThat(LeiResolver.nameVariants("BT Group plc")).containsExactly("BT Group plc", "BT Group Public Limited Company");
        assertThat(LeiResolver.nameVariants("Vodafone Group Public Limited Company"))
                .containsExactly("Vodafone Group Public Limited Company", "Vodafone Group PLC");
        assertThat(LeiResolver.nameVariants("Apple Inc.")).containsExactly("Apple Inc.");
    }

    @Test
    void emptyWhenNothingActive() {
        when(gleif.findByLegalName(anyString(), anyString())).thenReturn(List.of(
                new LeiRecord("X", "GONE PLC", "1", "INACTIVE", "RETIRED")));
        assertThat(resolver.resolve("Gone PLC", "GB")).isEmpty();
    }
}

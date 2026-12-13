package app.newstracker.company;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CompanyNamesTest {

    @Test
    void ukNames() {
        assertThat(CompanyNames.aliasesFor("Vodafone Group Public Limited Company"))
                .containsExactly("Vodafone Group", "Vodafone");
        assertThat(CompanyNames.aliasesFor("Lloyds Banking Group plc"))
                .containsExactly("Lloyds Banking Group", "Lloyds Banking", "Lloyds");
        assertThat(CompanyNames.aliasesFor("Rolls-Royce Holdings plc")).containsExactly("Rolls-Royce Holdings", "Rolls-Royce");
        assertThat(CompanyNames.aliasesFor("BT Group plc")).containsExactly("BT Group", "BT");
    }

    @Test
    void usNames() {
        assertThat(CompanyNames.aliasesFor("Apple Inc.")).containsExactly("Apple");
        assertThat(CompanyNames.aliasesFor("NVIDIA Corporation")).containsExactly("NVIDIA");
        assertThat(CompanyNames.aliasesFor("Alphabet Inc. Class A")).containsExactly("Alphabet");
        assertThat(CompanyNames.aliasesFor("Meta Platforms, Inc.")).containsExactly("Meta Platforms", "Meta");
        assertThat(CompanyNames.aliasesFor("Amazon.com, Inc.")).containsExactly("Amazon.com", "Amazon");
    }

    @Test
    void dropsCommonWordsThatWouldMatchOrdinaryHeadlines() {
        assertThat(CompanyNames.aliasesFor("Next plc")).isEmpty();
        assertThat(CompanyNames.aliasesFor("General Motors Company")).containsExactly("General Motors");
        assertThat(CompanyNames.aliasesFor("British American Tobacco p.l.c.")).containsExactly("British American Tobacco");
    }

    @Test
    void noAliasWhenNameHasNoSuffix() {
        assertThat(CompanyNames.aliasesFor("Tesla")).isEmpty();
    }
}

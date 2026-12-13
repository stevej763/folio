package app.newstracker.company;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CompanyNamesTest {

    @Test
    void stripsLegalSuffixes() {
        assertThat(CompanyNames.aliasesFor("Apple Inc.")).containsExactly("Apple");
        assertThat(CompanyNames.aliasesFor("NVIDIA Corp")).containsExactly("NVIDIA");
        assertThat(CompanyNames.aliasesFor("Alphabet Inc. Class A")).containsExactly("Alphabet");
    }

    @Test
    void addsDistinctiveFirstWordAndDropsDotCom() {
        assertThat(CompanyNames.aliasesFor("Meta Platforms Inc")).containsExactly("Meta Platforms", "Meta");
        assertThat(CompanyNames.aliasesFor("Amazon.com Inc")).containsExactly("Amazon.com", "Amazon");
    }

    @Test
    void skipsGenericFirstWords() {
        assertThat(CompanyNames.aliasesFor("General Motors Co")).containsExactly("General Motors");
    }

    @Test
    void noAliasWhenNameHasNoSuffix() {
        assertThat(CompanyNames.aliasesFor("Tesla")).isEmpty();
    }
}

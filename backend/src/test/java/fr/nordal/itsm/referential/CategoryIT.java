package fr.nordal.itsm.referential;

import static org.assertj.core.api.Assertions.assertThat;

import fr.nordal.itsm.OracleIntegrationTest;
import fr.nordal.itsm.security.TestIdentityProvider;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatusCode;
import org.springframework.web.client.RestClient;

/** Category tree read by the application account from the data loaded by the migrations. */
class CategoryIT extends OracleIntegrationTest {

    @LocalServerPort
    int port;

    @Autowired
    CategoryDirectory directory;

    @Test
    void lists_the_active_categories_as_a_tree_in_french_order() {
        List<CategoryResponse> roots = categories();

        assertThat(roots)
                .extracting(CategoryResponse::label)
                .containsExactly("Applications métier", "Comptes et accès", "Logiciel", "Matériel", "Réseau");
        assertThat(roots).flatExtracting(CategoryResponse::subcategories).hasSize(17);

        CategoryResponse hardware = root(roots, "HARDWARE");
        assertThat(hardware.defaultGroup().code()).isEqualTo("WORKSTATION");
        // French collation: "Écran" sorts with the E, not after the Z as in binary order.
        assertThat(hardware.subcategories())
                .extracting(CategoryResponse::label)
                .containsExactly("Écran et périphériques", "Imprimante", "Poste de travail", "Téléphone mobile");
    }

    @Test
    void a_subcategory_without_its_own_group_inherits_the_group_of_its_root() {
        CategoryResponse vpn = subcategory(categories(), "NETWORK", "NET_VPN");

        assertThat(vpn.defaultGroup().code()).isEqualTo("NETWORK_TELECOM");
        assertThat(vpn.defaultGroup().label()).isEqualTo("Réseau et télécom");
        assertThat(vpn.subcategories()).isEmpty();
    }

    @Test
    void a_deactivated_subcategory_is_not_offered_any_more() {
        deactivate("NET_VPN");
        try {
            assertThat(root(categories(), "NETWORK").subcategories())
                    .extracting(CategoryResponse::code)
                    .doesNotContain("NET_VPN")
                    .contains("NET_WIFI");
        } finally {
            reactivate("NET_VPN");
        }
    }

    @Test
    void a_deactivated_root_hides_its_subcategories_too() {
        deactivate("SOFTWARE");
        try {
            List<CategoryResponse> roots = categories();
            assertThat(roots).extracting(CategoryResponse::code).doesNotContain("SOFTWARE");
            assertThat(roots)
                    .flatExtracting(CategoryResponse::subcategories)
                    .extracting(CategoryResponse::code)
                    .doesNotContain("SW_OFFICE", "SW_EMAIL", "SW_INSTALLATION");
        } finally {
            reactivate("SOFTWARE");
        }
    }

    @Test
    void requires_an_authenticated_user() {
        HttpStatusCode status =
                client().get().uri("/api/v1/categories").exchange((request, response) -> response.getStatusCode());

        assertThat(status.value()).isEqualTo(401);
    }

    @Test
    void the_directory_gives_the_group_of_an_active_subcategory_only() {
        assertThat(directory.defaultGroupOfActiveCategory(idOf("CATEGORY", "NET_VPN")))
                .hasValue(idOf("SUPPORT_GROUP", "NETWORK_TELECOM"));
        // A root category is too vague to route a ticket (decision of 2026-12-14).
        assertThat(directory.defaultGroupOfActiveCategory(idOf("CATEGORY", "NETWORK")))
                .isEmpty();
        assertThat(directory.defaultGroupOfActiveCategory(999_999)).isEmpty();
    }

    @Test
    void the_directory_refuses_an_inactive_subcategory_or_one_under_an_inactive_root() {
        deactivate("NET_VPN");
        try {
            assertThat(directory.defaultGroupOfActiveCategory(idOf("CATEGORY", "NET_VPN")))
                    .isEmpty();
        } finally {
            reactivate("NET_VPN");
        }
        deactivate("NETWORK");
        try {
            assertThat(directory.defaultGroupOfActiveCategory(idOf("CATEGORY", "NET_WIFI")))
                    .isEmpty();
        } finally {
            reactivate("NETWORK");
        }
    }

    private static long idOf(String table, String code) {
        return ownerJdbcClient()
                .sql("SELECT ID FROM " + table + " WHERE CODE = :code")
                .param("code", code)
                .query(Long.class)
                .single();
    }

    private List<CategoryResponse> categories() {
        return client().get()
                .uri("/api/v1/categories")
                .header("Authorization", "Bearer " + TestIdentityProvider.token())
                .retrieve()
                .body(new ParameterizedTypeReference<>() {});
    }

    private RestClient client() {
        return RestClient.create("http://localhost:" + port);
    }

    private static CategoryResponse root(List<CategoryResponse> roots, String code) {
        return roots.stream()
                .filter(root -> root.code().equals(code))
                .findFirst()
                .orElseThrow();
    }

    private static CategoryResponse subcategory(List<CategoryResponse> roots, String rootCode, String code) {
        return root(roots, rootCode).subcategories().stream()
                .filter(sub -> sub.code().equals(code))
                .findFirst()
                .orElseThrow();
    }

    // The application account may only read: test data is changed as the schema owner.
    private static void deactivate(String code) {
        setActive(code, false);
    }

    private static void reactivate(String code) {
        setActive(code, true);
    }

    private static void setActive(String code, boolean active) {
        int updated = ownerJdbcClient()
                .sql("UPDATE CATEGORY SET ACTIVE = :active WHERE CODE = :code")
                .param("active", active)
                .param("code", code)
                .update();
        assertThat(updated).isOne();
    }
}

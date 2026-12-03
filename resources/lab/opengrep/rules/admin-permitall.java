// Pruebas de lab.admin-permitall. Correr: opengrep --test resources/lab/opengrep/rules
class AdminPermitAllTest {

    void bad(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(auth -> {
            // ruleid: lab.admin-permitall
            auth.requestMatchers("/admin/**").permitAll();
            // ruleid: lab.admin-permitall
            auth.requestMatchers("/api/admin/**").permitAll();
            // ruleid: lab.admin-permitall
            auth.requestMatchers("/api/v1/admin/users").permitAll();
            // ruleid: lab.admin-permitall
            auth.requestMatchers(HttpMethod.GET, "/api/admin/**").permitAll();
            // ruleid: lab.admin-permitall
            auth.requestMatchers("/api/auth/**", "/api/admin/**").permitAll();
            // ruleid: lab.admin-permitall
            auth.requestMatchers(new AntPathRequestMatcher("/admin/**")).permitAll();
        });
    }

    void badLegacy(HttpSecurity http) throws Exception {
        // ruleid: lab.admin-permitall
        http.authorizeRequests().antMatchers("/admin/**").permitAll();
    }

    void ok(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(auth -> {
            // ok: lab.admin-permitall
            auth.requestMatchers("/api/admin/**").hasRole("ADMIN");
            // ok: lab.admin-permitall
            auth.requestMatchers("/admin/**").authenticated();
            // ok: lab.admin-permitall
            auth.requestMatchers("/api/auth/**").permitAll();
            // ok: lab.admin-permitall
            auth.requestMatchers(HttpMethod.GET, "/api/products/", "/api/products/{id}").permitAll();
            // ok: lab.admin-permitall
            auth.requestMatchers("/api/administrators/**").permitAll();
            // ok: lab.admin-permitall
            auth.requestMatchers("/actuator/health/**", "/actuator/prometheus").permitAll();
        });
    }
}

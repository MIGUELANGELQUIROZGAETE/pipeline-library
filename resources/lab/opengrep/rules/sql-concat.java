// Pruebas de lab.sql-concat. Correr: opengrep --test resources/lab/opengrep/rules
class SqlConcatTest {

    void bad(JdbcTemplate jdbc, EntityManager em, Statement st, Connection conn, String customer) throws Exception {
        // ruleid: lab.sql-concat
        jdbc.queryForList("SELECT * FROM invoices WHERE customer = '" + customer + "'");

        String sql = "SELECT * FROM invoices WHERE customer = '" + customer + "'";
        // ruleid: lab.sql-concat
        jdbc.queryForList(sql);

        // ruleid: lab.sql-concat
        em.createNativeQuery("SELECT * FROM invoices WHERE customer = " + customer);

        // ruleid: lab.sql-concat
        em.createQuery("FROM Invoice WHERE customer = '" + customer + "'");

        // ruleid: lab.sql-concat
        st.executeQuery(String.format("SELECT * FROM invoices WHERE customer = '%s'", customer));

        // ruleid: lab.sql-concat
        conn.prepareStatement("SELECT * FROM invoices WHERE customer = '" + customer + "'");

        // ruleid: lab.sql-concat
        jdbc.update("DELETE FROM invoices WHERE customer = '" + customer + "'");
    }

    void ok(JdbcTemplate jdbc, EntityManager em, Connection conn, String customer, long id) throws Exception {
        // ok: lab.sql-concat
        jdbc.queryForList("SELECT * FROM invoices WHERE customer = ?", customer);

        // ok: lab.sql-concat
        jdbc.queryForList("SELECT * FROM invoices WHERE id = ?", "x" + id);

        // ok: lab.sql-concat
        jdbc.queryForList("SELECT * " + "FROM invoices");

        // ok: lab.sql-concat
        em.createQuery("FROM Invoice WHERE customer = :c").setParameter("c", customer);

        // ok: lab.sql-concat
        conn.prepareStatement("SELECT * FROM invoices WHERE customer = ?");

        // ok: lab.sql-concat
        System.out.println("customer=" + customer);
    }
}

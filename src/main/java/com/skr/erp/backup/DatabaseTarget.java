package com.skr.erp.backup;

import com.skr.erp.exception.BusinessException;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Connection details of the app's own database, read from spring.datasource.*.
record DatabaseTarget(String host, String port, String database, String username, String password) {

    private static final Pattern JDBC_URL = Pattern.compile("jdbc:postgresql://([^:/]+)(?::(\\d+))?/([^?;]+).*");

    static DatabaseTarget from(DataSourceProperties props) {
        Matcher m = JDBC_URL.matcher(props.getUrl() == null ? "" : props.getUrl());
        if (!m.matches()) {
            throw new BusinessException("Backup supports only a PostgreSQL database URL.");
        }
        String port = m.group(2) != null ? m.group(2) : "5432";
        return new DatabaseTarget(m.group(1), port, m.group(3), props.getUsername(), props.getPassword());
    }
}

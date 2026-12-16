package com.securewatch.securewatch.security;

public final class Permissions {

    public static final String USER_READ = "USER_READ";
    public static final String USER_CREATE = "USER_CREATE";
    public static final String USER_UPDATE = "USER_UPDATE";
    public static final String USER_ROLE_ASSIGN = "USER_ROLE_ASSIGN";

    public static final String ROLE_READ = "ROLE_READ";
    public static final String ROLE_MANAGE = "ROLE_MANAGE";
    public static final String PERMISSION_READ = "PERMISSION_READ";

    public static final String SYSTEM_READ = "SYSTEM_READ";
    public static final String SYSTEM_MANAGE = "SYSTEM_MANAGE";

    public static final String LOG_READ = "LOG_READ";

    public static final String ALERT_READ = "ALERT_READ";
    public static final String ALERT_ACKNOWLEDGE = "ALERT_ACKNOWLEDGE";

    public static final String INCIDENT_READ = "INCIDENT_READ";
    public static final String INCIDENT_CREATE = "INCIDENT_CREATE";
    public static final String INCIDENT_UPDATE = "INCIDENT_UPDATE";
    public static final String INCIDENT_ASSIGN = "INCIDENT_ASSIGN";
    public static final String INCIDENT_CLOSE = "INCIDENT_CLOSE";

    public static final String RULE_READ = "RULE_READ";
    public static final String RULE_CREATE = "RULE_CREATE";
    public static final String RULE_UPDATE = "RULE_UPDATE";
    public static final String RULE_DELETE = "RULE_DELETE";

    public static final String STATS_READ = "STATS_READ";

    private Permissions() {}
}

package com.search.service.context;

/**
 * Thread-local store for the current request's tenant identifier.
 *
 * Lifecycle:
 *  - Set by TenantInterceptor.preHandle()  before controller execution
 *  - Cleared by TenantInterceptor.afterCompletion()  after response is written
 *
 * All downstream components (services, repositories, schedulers) must read
 * tenantId exclusively via this class to maintain proper isolation.
 */
public final class TenantContext {

    private static final ThreadLocal<String> CURRENT_TENANT = new ThreadLocal<>();

    private TenantContext() {}

    public static void setTenantId(String tenantId) {
        CURRENT_TENANT.set(tenantId);
    }

    public static String getTenantId() {
        return CURRENT_TENANT.get();
    }

    /**
     * Must be called at the end of every request to prevent ThreadLocal leaks
     * in thread-pool environments (Tomcat, virtual threads).
     */
    public static void clear() {
        CURRENT_TENANT.remove();
    }
}

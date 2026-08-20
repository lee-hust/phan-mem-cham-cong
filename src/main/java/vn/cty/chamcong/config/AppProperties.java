package vn.cty.chamcong.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.ZoneId;

/** Ánh xạ nhánh cấu hình {@code app.*} trong application.yml. */
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private String timezone = "Asia/Ho_Chi_Minh";
    private Long defaultCompanyId = 1L;
    private Jwt jwt = new Jwt();
    private Security security = new Security();
    private Storage storage = new Storage();
    private Scheduler scheduler = new Scheduler();
    private Simulation simulation = new Simulation();

    public ZoneId zoneId() {
        return ZoneId.of(timezone);
    }

    public String getTimezone() {
        return timezone;
    }

    public void setTimezone(String timezone) {
        this.timezone = timezone;
    }

    public Long getDefaultCompanyId() {
        return defaultCompanyId;
    }

    public void setDefaultCompanyId(Long defaultCompanyId) {
        this.defaultCompanyId = defaultCompanyId;
    }

    public Jwt getJwt() {
        return jwt;
    }

    public void setJwt(Jwt jwt) {
        this.jwt = jwt;
    }

    public Security getSecurity() {
        return security;
    }

    public void setSecurity(Security security) {
        this.security = security;
    }

    public Storage getStorage() {
        return storage;
    }

    public void setStorage(Storage storage) {
        this.storage = storage;
    }

    public Scheduler getScheduler() {
        return scheduler;
    }

    public void setScheduler(Scheduler scheduler) {
        this.scheduler = scheduler;
    }

    public Simulation getSimulation() {
        return simulation;
    }

    public void setSimulation(Simulation simulation) {
        this.simulation = simulation;
    }

    public static class Jwt {
        private String secret;
        private String issuer = "chamcong";
        private int accessTokenMinutes = 30;
        private int refreshTokenDays = 14;

        public String getSecret() {
            return secret;
        }

        public void setSecret(String secret) {
            this.secret = secret;
        }

        public String getIssuer() {
            return issuer;
        }

        public void setIssuer(String issuer) {
            this.issuer = issuer;
        }

        public int getAccessTokenMinutes() {
            return accessTokenMinutes;
        }

        public void setAccessTokenMinutes(int accessTokenMinutes) {
            this.accessTokenMinutes = accessTokenMinutes;
        }

        public int getRefreshTokenDays() {
            return refreshTokenDays;
        }

        public void setRefreshTokenDays(int refreshTokenDays) {
            this.refreshTokenDays = refreshTokenDays;
        }
    }

    public static class Security {
        private int maxFailedLogin = 5;
        private int lockMinutes = 15;
        private int passwordMinLength = 8;
        private String corsAllowedOrigins = "http://localhost:3000";

        public int getMaxFailedLogin() {
            return maxFailedLogin;
        }

        public void setMaxFailedLogin(int maxFailedLogin) {
            this.maxFailedLogin = maxFailedLogin;
        }

        public int getLockMinutes() {
            return lockMinutes;
        }

        public void setLockMinutes(int lockMinutes) {
            this.lockMinutes = lockMinutes;
        }

        public int getPasswordMinLength() {
            return passwordMinLength;
        }

        public void setPasswordMinLength(int passwordMinLength) {
            this.passwordMinLength = passwordMinLength;
        }

        public String getCorsAllowedOrigins() {
            return corsAllowedOrigins;
        }

        public void setCorsAllowedOrigins(String corsAllowedOrigins) {
            this.corsAllowedOrigins = corsAllowedOrigins;
        }
    }

    public static class Storage {
        private String type = "LOCAL";
        private String basePath = "/var/chamcong/files";
        private String publicUrlPrefix = "/files";

        public String getType() {
            return type;
        }

        public void setType(String type) {
            this.type = type;
        }

        public String getBasePath() {
            return basePath;
        }

        public void setBasePath(String basePath) {
            this.basePath = basePath;
        }

        public String getPublicUrlPrefix() {
            return publicUrlPrefix;
        }

        public void setPublicUrlPrefix(String publicUrlPrefix) {
            this.publicUrlPrefix = publicUrlPrefix;
        }
    }

    /**
     * Lịch chạy các job. Giá trị đọc từ {@code app.scheduler.*} trong application.yml;
     * mọi biểu thức cron ở đây là cron 6 trường của Spring (có trường giây).
     */
    public static class Scheduler {

        private boolean enabled = true;
        private String dailyCalcCron = "0 30 0 * * *";
        private String realtimeCalcCron = "0 */15 * * * *";
        private String simulationDailyCron = "0 5 0 * * *";
        private String monthlyClosingCron = "0 0 2 1 * *";
        private String monthlyReportCron = "0 30 2 1 * *";
        private String yearlyReportCron = "0 0 3 1 1 *";
        private String partitionMaintenanceCron = "0 0 2 1 * *";
        private int recalcDaysBack = 7;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getDailyCalcCron() {
            return dailyCalcCron;
        }

        public void setDailyCalcCron(String dailyCalcCron) {
            this.dailyCalcCron = dailyCalcCron;
        }

        public String getRealtimeCalcCron() {
            return realtimeCalcCron;
        }

        public void setRealtimeCalcCron(String realtimeCalcCron) {
            this.realtimeCalcCron = realtimeCalcCron;
        }

        public String getSimulationDailyCron() {
            return simulationDailyCron;
        }

        public void setSimulationDailyCron(String simulationDailyCron) {
            this.simulationDailyCron = simulationDailyCron;
        }

        public String getMonthlyClosingCron() {
            return monthlyClosingCron;
        }

        public void setMonthlyClosingCron(String monthlyClosingCron) {
            this.monthlyClosingCron = monthlyClosingCron;
        }

        public String getMonthlyReportCron() {
            return monthlyReportCron;
        }

        public void setMonthlyReportCron(String monthlyReportCron) {
            this.monthlyReportCron = monthlyReportCron;
        }

        public String getYearlyReportCron() {
            return yearlyReportCron;
        }

        public void setYearlyReportCron(String yearlyReportCron) {
            this.yearlyReportCron = yearlyReportCron;
        }

        public String getPartitionMaintenanceCron() {
            return partitionMaintenanceCron;
        }

        public void setPartitionMaintenanceCron(String partitionMaintenanceCron) {
            this.partitionMaintenanceCron = partitionMaintenanceCron;
        }

        public int getRecalcDaysBack() {
            return recalcDaysBack;
        }

        public void setRecalcDaysBack(int recalcDaysBack) {
            this.recalcDaysBack = recalcDaysBack;
        }


    }

    /**
     * Tham số runner sinh dữ liệu chấm công mô phỏng.
     *
     * <p>Các xác suất dưới đây quyết định bộ dữ liệu trông giống thật đến đâu. Mặc định lấy
     * theo phân bố quan sát được ở doanh nghiệp sản xuất quy mô 2.000 người: khoảng 12% ngày
     * công có đi muộn, 2% nghỉ không phép, 18% có làm thêm sau ca.
     *
     * <p>{@code enabled} mặc định TẮT — runner ghi hàng triệu bản ghi, không được phép tự
     * chạy khi ai đó vô tình khởi động ứng dụng trên môi trường thật.
     */
    public static class Simulation {

        private boolean enabled = false;
        private int employeeTarget = 2000;
        private int batchSize = 1000;
        private long randomSeed = 20260820L;
        private double lateProbability = 0.12;
        private double earlyLeaveProbability = 0.07;
        private double absentProbability = 0.02;
        private double leaveProbability = 0.04;
        private double overtimeProbability = 0.18;
        private double missingPunchProbability = 0.015;
        private int maxLateMinutes = 45;
        private int maxEarlyLeaveMinutes = 40;
        private int maxOvertimeMinutes = 180;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public int getEmployeeTarget() {
            return employeeTarget;
        }

        public void setEmployeeTarget(int employeeTarget) {
            this.employeeTarget = employeeTarget;
        }

        public int getBatchSize() {
            return batchSize;
        }

        public void setBatchSize(int batchSize) {
            this.batchSize = batchSize;
        }

        public long getRandomSeed() {
            return randomSeed;
        }

        public void setRandomSeed(long randomSeed) {
            this.randomSeed = randomSeed;
        }

        public double getLateProbability() {
            return lateProbability;
        }

        public void setLateProbability(double lateProbability) {
            this.lateProbability = lateProbability;
        }

        public double getEarlyLeaveProbability() {
            return earlyLeaveProbability;
        }

        public void setEarlyLeaveProbability(double earlyLeaveProbability) {
            this.earlyLeaveProbability = earlyLeaveProbability;
        }

        public double getAbsentProbability() {
            return absentProbability;
        }

        public void setAbsentProbability(double absentProbability) {
            this.absentProbability = absentProbability;
        }

        public double getLeaveProbability() {
            return leaveProbability;
        }

        public void setLeaveProbability(double leaveProbability) {
            this.leaveProbability = leaveProbability;
        }

        public double getOvertimeProbability() {
            return overtimeProbability;
        }

        public void setOvertimeProbability(double overtimeProbability) {
            this.overtimeProbability = overtimeProbability;
        }

        public double getMissingPunchProbability() {
            return missingPunchProbability;
        }

        public void setMissingPunchProbability(double missingPunchProbability) {
            this.missingPunchProbability = missingPunchProbability;
        }

        public int getMaxLateMinutes() {
            return maxLateMinutes;
        }

        public void setMaxLateMinutes(int maxLateMinutes) {
            this.maxLateMinutes = maxLateMinutes;
        }

        public int getMaxEarlyLeaveMinutes() {
            return maxEarlyLeaveMinutes;
        }

        public void setMaxEarlyLeaveMinutes(int maxEarlyLeaveMinutes) {
            this.maxEarlyLeaveMinutes = maxEarlyLeaveMinutes;
        }

        public int getMaxOvertimeMinutes() {
            return maxOvertimeMinutes;
        }

        public void setMaxOvertimeMinutes(int maxOvertimeMinutes) {
            this.maxOvertimeMinutes = maxOvertimeMinutes;
        }
    }
}

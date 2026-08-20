package vn.cty.chamcong.domain.calc;

/**
 * Kiểm tra vị trí chấm công mobile có nằm trong phạm vi cho phép của chi nhánh không.
 *
 * <p>Dùng công thức Haversine trên bán kính Trái Đất trung bình. Sai số của công thức này
 * (dưới 0,5%) là không đáng kể so với sai số GPS của điện thoại.
 */
public final class GeofenceValidator {

    private static final double EARTH_RADIUS_M = 6_371_008.8;

    /** Khoảng cách giữa hai điểm, đơn vị mét. */
    public double distanceMeters(GeoPoint a, GeoPoint b) {
        double lat1 = Math.toRadians(a.latitude());
        double lat2 = Math.toRadians(b.latitude());
        double dLat = lat2 - lat1;
        double dLon = Math.toRadians(b.longitude() - a.longitude());

        double h = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(lat1) * Math.cos(lat2) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_M * Math.asin(Math.min(1.0, Math.sqrt(h)));
    }

    /** True nếu điểm chấm công nằm trong bán kính cho phép. */
    public boolean withinFence(GeoPoint punch, GeoPoint branch, int radiusMeters) {
        return distanceMeters(punch, branch) <= radiusMeters;
    }
}

package cn.edu.tju.takeout.common;

public final class ContactMask {
    private ContactMask() {}

    public static String adminPhone(String phone) {
        if (phone == null) {
            return "";
        }
        String normalized = phone.trim();
        return normalized.length() < 7 ? "***" : orderPhone(normalized);
    }

    public static String orderPhone(String phone) {
        if (phone == null || phone.length() < 7) {
            return phone;
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    public static String orderAddress(String address) {
        if (address == null || address.length() <= 4) {
            return address;
        }
        return address.substring(0, 2) + "****" + address.substring(address.length() - 2);
    }
}

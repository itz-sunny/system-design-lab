package dev.systemdesignlab.shortener;

final class Base62 {
    private static final String ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";

    private Base62() {}

    static String encode(long value) {
        if (value < 0) throw new IllegalArgumentException("ID must be non-negative");
        StringBuilder output = new StringBuilder();
        do {
            output.append(ALPHABET.charAt((int) (value % 62)));
            value /= 62;
        } while (value != 0);
        return output.reverse().toString();
    }
}

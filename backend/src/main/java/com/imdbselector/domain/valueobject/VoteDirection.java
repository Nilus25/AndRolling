package com.imdbselector.domain.valueobject;

public enum VoteDirection {
    UP(1),
    DOWN(-1);

    private final int value;

    VoteDirection(int value) {
        this.value = value;
    }

    public int value() {
        return value;
    }

    public static VoteDirection fromValue(int raw) {
        if (raw == 1) {
            return UP;
        }
        if (raw == -1) {
            return DOWN;
        }
        throw new IllegalArgumentException("VoteDirection must be 1 or -1, got: " + raw);
    }
}

package io.github.dromero001.gooduntil.service;

import java.util.UUID;

public final class NotFoundException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    NotFoundException(UUID id) {
        super("There is no quote " + id + " any more");
    }
}

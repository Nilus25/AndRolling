package com.imdbselector.application.port.out;

import com.imdbselector.domain.model.User;

import java.util.List;

public interface LegacyMigrationUserReader {
    List<User> findAll();
}

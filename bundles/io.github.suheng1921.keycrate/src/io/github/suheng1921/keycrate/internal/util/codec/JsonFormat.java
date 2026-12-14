/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.internal.util.codec;

import io.github.suheng1921.keycrate.api.ConnectionFormat;
import io.github.suheng1921.keycrate.api.ConnectionSnapshot;
import io.github.suheng1921.keycrate.api.CredentialException;
import io.github.suheng1921.keycrate.api.FormatOptions;
import io.github.suheng1921.keycrate.internal.util.Json;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Plain JSON export/import format.
 * <p>
 * The document always carries {@code schemaVersion} so future versions can migrate. Without
 * {@link FormatOptions#includePasswords()} the {@code password} member is written as {@code null}.
 * </p>
 */
public final class JsonFormat implements ConnectionFormat {

    public static final int SCHEMA_VERSION = 1;

    private static final String ID = "json";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "JSON";
    }

    @Override
    public String fileExtension() {
        return "json";
    }

    @Override
    public boolean isEncrypted() {
        return false;
    }

    @Override
    public byte[] write(List<ConnectionSnapshot> connections, FormatOptions options) {
        Json.Obj root = Json.object()
                .putNumber("schemaVersion", SCHEMA_VERSION)
                .putString("generator", "KeyCrate")
                .putString("exportedAt", OffsetDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
        Json.Arr items = Json.array();
        for (ConnectionSnapshot connection : connections) {
            items.addObject(toJson(connection, options != null && options.includePasswords()));
        }
        root.putArray("connections", items);
        return Json.write(root).getBytes(StandardCharsets.UTF_8);
    }

    private static Json.Obj toJson(ConnectionSnapshot connection, boolean includePasswords) {
        Json.Obj json = Json.object()
                .putString("name", connection.name())
                .putString("provider", connection.provider())
                .putString("driverId", connection.driverId())
                .putString("driverName", connection.driverName())
                .putString("url", connection.url())
                .putString("userName", connection.userName());
        if (includePasswords) {
            json.putString("password", connection.password());
        } else {
            json.putNull("password");
        }
        json.putBoolean("savePassword", connection.savePassword());
        return json;
    }

    @Override
    public List<ConnectionSnapshot> read(byte[] content, FormatOptions options) throws CredentialException {
        if (content == null || content.length == 0) {
            throw new CredentialException("The JSON file is empty");
        }
        String text = new String(content, StandardCharsets.UTF_8);
        Json.Obj root;
        try {
            Json.Value value = Json.parse(text);
            if (!(value instanceof Json.Obj obj)) {
                throw new CredentialException("The JSON file does not contain an object at the root");
            }
            root = obj;
        } catch (Json.JsonException e) {
            throw new CredentialException("Invalid JSON: " + e.getMessage(), e);
        }
        int schema = root.integer("schemaVersion", SCHEMA_VERSION);
        if (schema > SCHEMA_VERSION) {
            throw new CredentialException("Unsupported schemaVersion " + schema + " (this build supports " + SCHEMA_VERSION + ")");
        }
        List<ConnectionSnapshot> result = new ArrayList<>();
        for (Json.Value item : root.array("connections").items()) {
            if (!(item instanceof Json.Obj obj)) {
                throw new CredentialException("connections[] entries must be objects");
            }
            String name = obj.string("name", "");
            if (name.isBlank()) {
                throw new CredentialException("connections[] entry without a name");
            }
            result.add(new ConnectionSnapshot(
                    name,
                    obj.string("provider", ""),
                    obj.string("driverId", ""),
                    obj.string("driverName", ""),
                    obj.string("url", ""),
                    obj.string("userName", ""),
                    obj.string("password", ""),
                    obj.bool("savePassword", false)));
        }
        return result;
    }
}

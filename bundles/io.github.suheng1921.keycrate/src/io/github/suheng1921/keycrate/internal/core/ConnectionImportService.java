/*
 * SPDX-License-Identifier: Apache-2.0
 * Copyright (c) 2026 suheng1921
 */
package io.github.suheng1921.keycrate.internal.core;

import io.github.suheng1921.keycrate.api.ConnectionSnapshot;
import io.github.suheng1921.keycrate.api.CredentialException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.jkiss.dbeaver.model.DBPDataSourceContainer;

/**
 * Imports snapshots into the active DBeaver project.
 * <p>
 * Import is a two step process: {@link #plan(List, Strategy)} reports what would happen so the
 * dialog can show a preview, and {@link #apply(List)} performs the changes.
 * </p>
 */
public final class ConnectionImportService {

    /** How an imported connection is matched against the existing ones. */
    public enum Strategy {
        URL_AND_USER("Match URL and user name"),
        NAME("Match connection name"),
        ALWAYS_NEW("Always create a new connection");

        private final String label;

        Strategy(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    /** What happens to one imported connection. */
    public enum Action {
        CREATE,
        UPDATE,
        SKIP
    }

    /** One planned change. */
    public record Plan(ConnectionSnapshot item, Action action, String existingName, String reason) {

        public boolean isChange() {
            return action != Action.SKIP;
        }
    }

    /** Outcome of {@link #apply(List)}. */
    public record Result(int created, int updated, int skipped) {

        public int total() {
            return created + updated + skipped;
        }
    }

    private final ConnectionRepository repository = new ConnectionRepository();
    private final DBeaverCredentialReader reader = new DBeaverCredentialReader();

    /** Computes the preview rows for the given input. */
    public List<Plan> plan(List<ConnectionSnapshot> incoming, Strategy strategy) throws CredentialException {
        List<ConnectionSnapshot> existing = reader.readAll();
        Map<String, DBPDataSourceContainer> containers = new HashMap<>();
        for (DBPDataSourceContainer container : reader.dataSources()) {
            containers.put(container.getName(), container);
        }
        List<Plan> plans = new ArrayList<>(incoming.size());
        for (ConnectionSnapshot item : incoming) {
            plans.add(planOne(item, existing, containers, strategy));
        }
        return plans;
    }

    private Plan planOne(ConnectionSnapshot item, List<ConnectionSnapshot> existing,
                         Map<String, DBPDataSourceContainer> containers, Strategy strategy) {
        if (item.name().isBlank() && item.url().isBlank()) {
            return new Plan(item, Action.SKIP, null, "The entry has neither a name nor a URL");
        }
        if (strategy == Strategy.ALWAYS_NEW) {
            return new Plan(item, Action.CREATE, null, "New connection");
        }
        if (strategy == Strategy.NAME) {
            for (ConnectionSnapshot candidate : existing) {
                if (candidate.name().equalsIgnoreCase(item.name())) {
                    return new Plan(item, Action.UPDATE, candidate.name(), "Same connection name");
                }
            }
            return new Plan(item, Action.CREATE, null, "No connection with this name");
        }
        for (ConnectionSnapshot candidate : existing) {
            if (sameUrl(candidate.url(), item.url()) && sameText(candidate.userName(), item.userName())) {
                return new Plan(item, Action.UPDATE, candidate.name(), "Same URL and user name");
            }
        }
        return new Plan(item, Action.CREATE, null, "No connection with this URL and user name");
    }

    /** Applies the planned changes; individual failures are reported in the thrown exception. */
    public Result apply(List<Plan> plans) throws CredentialException {
        int created = 0;
        int updated = 0;
        int skipped = 0;
        for (Plan plan : plans) {
            switch (plan.action()) {
                case SKIP -> skipped++;
                case CREATE -> {
                    try {
                        repository.create(plan.item());
                        created++;
                    } catch (CredentialException e) {
                        skipped++;
                    }
                }
                case UPDATE -> {
                    DBPDataSourceContainer container = findContainer(plan.existingName());
                    if (container == null) {
                        skipped++;
                        continue;
                    }
                    try {
                        repository.update(container, plan.item());
                        updated++;
                    } catch (CredentialException e) {
                        skipped++;
                    }
                }
                default -> skipped++;
            }
        }
        return new Result(created, updated, skipped);
    }

    private DBPDataSourceContainer findContainer(String name) throws CredentialException {
        if (name == null) {
            return null;
        }
        for (DBPDataSourceContainer container : reader.dataSources()) {
            if (name.equals(container.getName())) {
                return container;
            }
        }
        return null;
    }

    private static boolean sameUrl(String left, String right) {
        return normalizeUrl(left).equals(normalizeUrl(right));
    }

    private static String normalizeUrl(String url) {
        return url == null ? "" : url.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean sameText(String left, String right) {
        return (left == null ? "" : left.trim()).equalsIgnoreCase(right == null ? "" : right.trim());
    }
}

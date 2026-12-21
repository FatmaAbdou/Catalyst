package org.catalyst.model.admin;

public record LookupEntry(int id, String name, String description, boolean active) {
    @Override
    public String toString() {
        return active ? name : name + " (retired)";
    }
}

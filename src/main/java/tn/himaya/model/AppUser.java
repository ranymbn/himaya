package tn.himaya.model;

public class AppUser {
    public enum Role { CHEF, LIVREUR }

    public final String username;
    public final String salt;
    public final String hash;
    public final Role role;
    public final int riderId;

    public AppUser(String username, String salt, String hash, Role role, int riderId) {
        this.username = username;
        this.salt = salt;
        this.hash = hash;
        this.role = role;
        this.riderId = riderId;
    }
}

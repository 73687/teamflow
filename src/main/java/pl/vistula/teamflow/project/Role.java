package pl.vistula.teamflow.project;

/** Order matters: every next role can do everything the previous one can. */
public enum Role {
    VIEWER, MEMBER, OWNER;

    public boolean atLeast(Role required) {
        return compareTo(required) >= 0;
    }
}

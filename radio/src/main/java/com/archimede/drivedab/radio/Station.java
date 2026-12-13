package com.archimede.drivedab.radio;
import java.util.Objects;
/** Broadcast identity includes ensemble and component, not name. */
public record Station(String ecc, String ensembleId, String serviceId, String componentId, String name, String ensemble) {
    public Station {
        for (String id : new String[]{ecc,ensembleId,serviceId,componentId}) {
            if (id == null || !id.matches("[0-9A-Fa-f]+")) throw new IllegalArgumentException("Invalid broadcast ID");
        }
        ecc=ecc.toUpperCase(java.util.Locale.ROOT); ensembleId=ensembleId.toUpperCase(java.util.Locale.ROOT);
        serviceId=serviceId.toUpperCase(java.util.Locale.ROOT); componentId=componentId.toUpperCase(java.util.Locale.ROOT);
        name=Objects.requireNonNull(name); ensemble=Objects.requireNonNull(ensemble);
    }
    public String key() { return ecc+":"+ensembleId+":"+serviceId+":"+componentId; }
}

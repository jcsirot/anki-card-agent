package org.chelonix.anki.resource;

import jakarta.annotation.security.PermitAll;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

@Path("/api/build-info")
@Produces(MediaType.APPLICATION_JSON)
@PermitAll
@Tag(name = "Build", description = "Build metadata")
public class BuildInfoResource {

    record BuildInfo(String commit) {}

    @GET
    @Operation(summary = "Build information", description = "Returns the git commit of the running build")
    public BuildInfo getBuildInfo() {
        Properties props = new Properties();
        try (InputStream is = Thread.currentThread().getContextClassLoader()
                .getResourceAsStream("git.properties")) {
            if (is != null) {
                props.load(is);
            }
        } catch (IOException ignored) {
        }

        String abbrev = props.getProperty("git.commit.id.abbrev", "unknown");
        boolean dirty  = Boolean.parseBoolean(props.getProperty("git.dirty", "false"));
        return new BuildInfo(dirty ? abbrev + "-dirty" : abbrev);
    }
}

package org.chelonix.anki.resource;

import io.quarkus.security.identity.SecurityIdentity;
import jakarta.annotation.security.RolesAllowed;
import jakarta.enterprise.inject.Instance;
import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.StreamingOutput;
import org.chelonix.anki.feature.FeatureFlags;
import org.chelonix.anki.mokuro.MokuroNotFoundException;
import org.chelonix.anki.mokuro.MokuroQuotaExceededException;
import org.chelonix.anki.mokuro.MokuroVolume;
import org.chelonix.anki.mokuro.MokuroVolumeStore;
import org.chelonix.anki.userconfig.FileUserConfigStore;
import org.eclipse.microprofile.openapi.annotations.Operation;
import org.eclipse.microprofile.openapi.annotations.tags.Tag;
import org.jboss.logging.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLConnection;
import java.util.List;

@Path("/api/mokuro")
@Produces(MediaType.APPLICATION_JSON)
@RolesAllowed("user")
@Tag(name = "Mokuro", description = "Private Mokuro volume storage and reading")
public class MokuroResource {

    private static final Logger LOG = Logger.getLogger(MokuroResource.class);

    record BeginUploadRequest(String mokuroPath, List<MokuroVolumeStore.FileDescriptor> files) {}
    record LastPageRequest(int lastPage) {}
    record ErrorResponse(String error) {}
    record QuotaErrorResponse(String error, long usedBytes, long requestedBytes, long quotaBytes) {}

    @Inject
    Instance<MokuroVolumeStore> store;

    @Inject
    SecurityIdentity identity;

    @Inject
    FeatureFlags featureFlags;

    @GET
    @Path("/volumes")
    @Operation(summary = "List the current user's Mokuro volumes and quota")
    public MokuroVolumeStore.Library listVolumes() {
        requireFeatureEnabled();
        return store.get().list(ownerId());
    }

    @GET
    @Path("/volumes/{volumeId}")
    @Operation(summary = "Get one Mokuro volume owned by the current user")
    public MokuroVolume getVolume(@PathParam("volumeId") String volumeId) {
        requireFeatureEnabled();
        return store.get().get(ownerId(), volumeId).orElseThrow(this::notFound);
    }

    @POST
    @Path("/uploads")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Reserve quota and begin a Mokuro volume upload")
    public MokuroVolumeStore.UploadSession beginUpload(BeginUploadRequest request) {
        requireFeatureEnabled();
        if (request == null) {
            throw badRequest("La requête d’import est invalide.");
        }
        try {
            return store.get().beginUpload(ownerId(), request.mokuroPath(), request.files());
        } catch (MokuroQuotaExceededException e) {
            throw new WebApplicationException(
                    Response.status(Response.Status.CONFLICT)
                            .entity(new QuotaErrorResponse(e.getMessage(), e.usedBytes(), e.requestedBytes(), e.quotaBytes()))
                            .build()
            );
        } catch (IllegalArgumentException e) {
            throw badRequest(e.getMessage());
        }
    }

    @POST
    @Path("/uploads/{uploadId}/target")
    @Operation(summary = "Create a restricted upload destination for one file")
    public MokuroVolumeStore.UploadTarget createUploadTarget(
            @PathParam("uploadId") String uploadId,
            @QueryParam("path") String path
    ) {
        requireFeatureEnabled();
        try {
            return store.get().createUploadTarget(ownerId(), uploadId, path);
        } catch (MokuroNotFoundException e) {
            throw notFound();
        } catch (IllegalArgumentException e) {
            throw badRequest(e.getMessage());
        }
    }

    @PUT
    @Path("/uploads/{uploadId}/file")
    @Consumes(MediaType.APPLICATION_OCTET_STREAM)
    @Operation(summary = "Upload one file to the local development backend")
    public Response uploadFile(
            @PathParam("uploadId") String uploadId,
            @QueryParam("path") String path,
            InputStream content
    ) {
        requireFeatureEnabled();
        try {
            store.get().uploadFile(ownerId(), uploadId, path, content);
            return Response.noContent().build();
        } catch (UnsupportedOperationException e) {
            throw new WebApplicationException(Response.Status.METHOD_NOT_ALLOWED);
        } catch (MokuroNotFoundException e) {
            throw notFound();
        } catch (IllegalArgumentException e) {
            throw badRequest(e.getMessage());
        }
    }

    @POST
    @Path("/uploads/{uploadId}/complete")
    @Operation(summary = "Validate and finalize a Mokuro volume upload")
    public MokuroVolume completeUpload(@PathParam("uploadId") String uploadId) {
        requireFeatureEnabled();
        try {
            return store.get().completeUpload(ownerId(), uploadId);
        } catch (MokuroNotFoundException e) {
            throw notFound();
        } catch (IllegalArgumentException e) {
            throw badRequest(e.getMessage());
        }
    }

    @DELETE
    @Path("/uploads/{uploadId}")
    @Operation(summary = "Cancel an incomplete Mokuro volume upload")
    public Response cancelUpload(@PathParam("uploadId") String uploadId) {
        requireFeatureEnabled();
        try {
            store.get().cancelUpload(ownerId(), uploadId);
            return Response.noContent().build();
        } catch (MokuroNotFoundException e) {
            throw notFound();
        } catch (IllegalArgumentException e) {
            throw badRequest(e.getMessage());
        }
    }

    @GET
    @Path("/volumes/{volumeId}/file")
    @Produces(MediaType.APPLICATION_OCTET_STREAM)
    @Operation(summary = "Read one file from a volume owned by the current user")
    public Response getFile(@PathParam("volumeId") String volumeId, @QueryParam("path") String path) {
        requireFeatureEnabled();
        InputStream input;
        try {
            input = store.get().openFile(ownerId(), volumeId, path);
        } catch (MokuroNotFoundException e) {
            throw notFound();
        } catch (IllegalArgumentException e) {
            throw badRequest(e.getMessage());
        }
        String contentType = URLConnection.guessContentTypeFromName(path);
        if (contentType == null) {
            contentType = MediaType.APPLICATION_OCTET_STREAM;
        }
        String responseType = contentType;
        StreamingOutput body = output -> {
            try (input) {
                input.transferTo(output);
            } catch (IOException e) {
                throw new WebApplicationException(e);
            }
        };
        return Response.ok(body, responseType).build();
    }

    @PUT
    @Path("/volumes/{volumeId}/last-page")
    @Consumes(MediaType.APPLICATION_JSON)
    @Operation(summary = "Save the current page of a Mokuro volume")
    public Response updateLastPage(@PathParam("volumeId") String volumeId, LastPageRequest request) {
        requireFeatureEnabled();
        if (request == null || request.lastPage() < 0) {
            throw badRequest("La page enregistrée est invalide.");
        }
        try {
            store.get().updateLastPage(ownerId(), volumeId, request.lastPage());
            return Response.noContent().build();
        } catch (MokuroNotFoundException e) {
            throw notFound();
        }
    }

    @DELETE
    @Path("/volumes/{volumeId}")
    @Operation(summary = "Delete a Mokuro volume and release its quota")
    public Response deleteVolume(@PathParam("volumeId") String volumeId) {
        requireFeatureEnabled();
        if (!store.get().delete(ownerId(), volumeId)) {
            throw notFound();
        }
        return Response.noContent().build();
    }

    private void requireFeatureEnabled() {
        try {
            if (!featureFlags.mangasEnabled(ownerId())) {
                throw new WebApplicationException(
                        Response.status(Response.Status.NOT_FOUND)
                                .entity(new ErrorResponse("La fonctionnalité Mangas n’est pas disponible."))
                                .build()
                );
            }
        } catch (IllegalStateException e) {
            LOG.error("Mangas feature flag is unavailable", e);
            throw new WebApplicationException(
                    Response.status(Response.Status.SERVICE_UNAVAILABLE)
                            .entity(new ErrorResponse("Impossible de vérifier l’accès aux mangas. Réessayez plus tard."))
                            .build()
            );
        }
    }

    private String ownerId() {
        return FileUserConfigStore.userIdFromEmail(identity.getPrincipal().getName());
    }

    private WebApplicationException badRequest(String message) {
        return new WebApplicationException(
                Response.status(Response.Status.BAD_REQUEST)
                        .entity(new ErrorResponse(message == null ? "La requête Mokuro est invalide." : message))
                        .build()
        );
    }

    private WebApplicationException notFound() {
        return new WebApplicationException(
                Response.status(Response.Status.NOT_FOUND)
                        .entity(new ErrorResponse("Volume ou fichier Mokuro introuvable."))
                        .build()
        );
    }
}

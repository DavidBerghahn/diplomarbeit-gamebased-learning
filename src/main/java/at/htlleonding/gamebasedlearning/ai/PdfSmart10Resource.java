package at.htlleonding.gamebasedlearning.ai;

import at.htlleonding.gamebasedlearning.auth.AuthProvider;
import at.htlleonding.gamebasedlearning.users.*;
import jakarta.inject.Inject;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;

@Path("/api/ai/smart10")
@Consumes(MediaType.APPLICATION_JSON)
@Produces(MediaType.APPLICATION_JSON)
public class PdfSmart10Resource {
    @Inject AuthProvider auth;
    @Inject UserService users;
    @Inject PdfSmart10Service generator;
    @POST
    public PdfSmart10Service.Result generate(@Context HttpHeaders headers,PdfSmart10Service.Input input) {
        var user=users.getOrCreateFromIdentity(auth.currentUser(headers));
        if(!user.active || (user.role!=UserRole.TEACHER && user.role!=UserRole.ADMIN))
            throw PdfSmart10Service.fail(403,"Nur aktive Lehrkräfte und Admins dürfen KI-Fragen erstellen.");
        return generator.generate(input);
    }
}

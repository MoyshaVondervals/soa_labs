package lab.hr.controller;

import jakarta.enterprise.context.RequestScoped;
import jakarta.ejb.EJB;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Response;
import lab.hr.api.HrApi;
import lab.hr.service.HrBusiness;

@Path("")
@RequestScoped
public class HrController implements HrApi {
  @EJB private HrBusiness service;

  @Override
  public Response fireWorker(String id) {
    return Response.temporaryRedirect(service.fireLocation(id)).build();
  }

  @Override
  public Response moveWorker(String workerId, String idFrom, String idTo) {
    return Response.ok(service.move(workerId, idFrom, idTo)).build();
  }
}

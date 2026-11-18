package lab.worker.controller;

import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Autowired;
import javax.ws.rs.Path;
import javax.ws.rs.core.Context;
import javax.ws.rs.core.Response;
import javax.ws.rs.core.UriInfo;
import java.net.URI;
import java.util.List;
import lab.worker.api.WorkerOrganizationsApi;
import lab.worker.api.WorkerQueriesApi;
import lab.worker.api.WorkersApi;
import lab.worker.api.model.CountResultDto;
import lab.worker.api.model.SalarySumDto;
import lab.worker.api.model.WorkerDto;
import lab.worker.dto.OrganizationAssignment;
import lab.worker.dto.WorkerInput;
import lab.worker.model.Position;
import lab.worker.model.Status;
import lab.worker.query.WorkerQueryParser;
import lab.worker.service.WorkerService;
import lab.worker.validation.BeanValidator;
import lab.worker.validation.JsonParamReader;
import lab.worker.validation.RequestParams;

@Path("")
@Component
public class WorkerController implements WorkersApi, WorkerQueriesApi, WorkerOrganizationsApi {
  @Autowired private WorkerService service;
  @Autowired private BeanValidator validator;
  @Context private UriInfo uriInfo;

  @Override
  public Response getWorkers(String page, String size, List<String> sort, List<String> filter) {
    int pageNumber = RequestParams.intInRange(page, "page", 1, 1, Integer.MAX_VALUE);
    int pageSize = RequestParams.intInRange(size, "size", 20, 1, 1000);
    return ok(service.findPage(WorkerQueryParser.parse(filter, sort), pageNumber, pageSize));
  }

  @Override
  public Response createWorker(String worker) {
    WorkerDto created = service.create(workerInput(worker));
    URI location = uriInfo.getAbsolutePathBuilder().path(String.valueOf(created.getId())).build();
    return Response.created(location).entity(created).build();
  }

  @Override
  public Response getWorkerById(String id) {
    return ok(service.findById(RequestParams.id(id, "id")));
  }

  @Override
  public Response replaceWorker(String id, String worker, String expectedStatus) {
    long workerId = RequestParams.id(id, "id");
    WorkerInput input = workerInput(worker);
    Status expected = RequestParams.optionalEnum(expectedStatus, "expectedStatus", Status.class);
    return ok(service.replace(workerId, input, expected));
  }

  @Override
  public Response updateWorkerStatus(String id, String status, String expectedStatus) {
    long workerId = RequestParams.id(id, "id");
    Status newStatus = RequestParams.requiredEnum(status, "status", Status.class);
    Status expected = RequestParams.optionalEnum(expectedStatus, "expectedStatus", Status.class);
    return ok(service.updateStatus(workerId, newStatus, expected));
  }

  @Override
  public Response deleteWorker(String id) {
    service.delete(RequestParams.id(id, "id"));
    return Response.noContent().build();
  }

  @Override
  public Response getWorkerOrganization(String id) {
    return ok(service.findOrganization(RequestParams.id(id, "id")));
  }

  @Override
  public Response setWorkerOrganization(String id, String assignment) {
    long workerId = RequestParams.id(id, "id");
    OrganizationAssignment value =
        validator.validate(
            JsonParamReader.read(
                assignment, "assignment", OrganizationAssignment.class, "expectedOrganizationId"));
    return ok(service.assignOrganization(workerId, value));
  }

  @Override
  public Response getSalarySum() {
    return ok(new SalarySumDto().sum(service.salarySum()));
  }

  @Override
  public Response countWorkersWithPositionGreaterThan(String position) {
    Position value = RequestParams.requiredEnum(position, "position", Position.class);
    return ok(new CountResultDto().count(service.countWithPositionGreaterThan(value)));
  }

  @Override
  public Response getWorkersByNameSubstring(String substring) {
    return ok(service.findByNameContaining(substring));
  }

  private WorkerInput workerInput(String raw) {
    return validator.validate(JsonParamReader.read(raw, "worker", WorkerInput.class));
  }

  private static Response ok(Object entity) {
    return Response.ok(entity).build();
  }
}

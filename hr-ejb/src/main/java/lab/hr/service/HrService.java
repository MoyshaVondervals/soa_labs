package lab.hr.service;

import jakarta.ejb.Stateless;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;
import jakarta.inject.Inject;
import java.net.URI;
import java.util.Objects;
import lab.hr.api.model.MoveResultDto;
import lab.hr.client.WorkerClient;
import lab.hr.config.Settings;
import lab.hr.dto.OrganizationAssignment;
import lab.hr.dto.WorkerOrganizationDto;
import lab.hr.exception.ApiException;
import lab.hr.validation.RequestParams;

@Stateless
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class HrService implements HrBusiness {
  @Inject private WorkerClient workerClient;

  public HrService() {}

  HrService(WorkerClient workerClient) {
    this.workerClient = workerClient;
  }

  @Override
  public URI fireLocation(String id) {
    long workerId = RequestParams.id(id, "id");
    return URI.create(Settings.workerPublicBaseUrl() + "/api/workers/" + workerId + "?status=FIRED");
  }

  @Override
  public MoveResultDto move(String worker, String source, String target) {
    long workerId = RequestParams.id(worker, "worker-id");
    long from = RequestParams.id(source, "id-from");
    long to = RequestParams.id(target, "id-to");
    if (from == to) throw ApiException.conflict("Source and target organizations are equal");
    WorkerOrganizationDto result =
        workerClient.assignOrganization(workerId, new OrganizationAssignment(from, to));
    if (result.worker() == null
        || !Objects.equals(result.worker().getId(), workerId)
        || !Objects.equals(result.organizationId(), to))
      throw ApiException.badGateway(
          "Worker API returned an unexpected response; check current organization before retrying");
    return new MoveResultDto().worker(result.worker()).organizationFrom(from).organizationTo(to);
  }
}

package lab.hr.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.net.URI;
import java.time.OffsetDateTime;
import lab.hr.api.model.CoordinatesDto;
import lab.hr.api.model.EyeColorDto;
import lab.hr.api.model.HairColorDto;
import lab.hr.api.model.MoveResultDto;
import lab.hr.api.model.PersonDto;
import lab.hr.api.model.PositionDto;
import lab.hr.api.model.StatusDto;
import lab.hr.api.model.WorkerDto;
import lab.hr.client.WorkerClient;
import lab.hr.dto.OrganizationAssignment;
import lab.hr.dto.WorkerOrganizationDto;
import lab.hr.exception.ApiException;
import org.junit.jupiter.api.Test;

class HrServiceTest {
  private static WorkerDto worker(long id) {
    return new WorkerDto()
        .id(id)
        .name("Ivan")
        .coordinates(new CoordinatesDto().x(1L).y(2L))
        .creationDate(OffsetDateTime.parse("2026-01-01T00:00:00Z"))
        .salary(100f)
        .position(PositionDto.BAKER)
        .status(StatusDto.HIRED)
        .person(new PersonDto().eyeColor(EyeColorDto.BROWN).hairColor(HairColorDto.RED));
  }

  private static WorkerClient answering(WorkerOrganizationDto result) {
    return new WorkerClient() {
      @Override
      public WorkerOrganizationDto assignOrganization(long id, OrganizationAssignment a) {
        assertEquals(new OrganizationAssignment(10L, 20L), a);
        return result;
      }
    };
  }

  @Test
  void moveReturnsWorkerAndOrganizations() {
    HrService service = new HrService(answering(new WorkerOrganizationDto(worker(7), 20L)));
    MoveResultDto result = service.move("7", "10", "20");
    assertEquals(
        new MoveResultDto().worker(worker(7)).organizationFrom(10L).organizationTo(20L), result);
  }

  @Test
  void moveToSameOrganizationIsConflictWithoutCallingWorker() {
    HrService service = new HrService(answering(null));
    assertEquals(409, assertThrows(ApiException.class, () -> service.move("7", "10", "10")).getStatus());
  }

  @Test
  void unexpectedWorkerAnswerIsBadGateway() {
    HrService service = new HrService(answering(new WorkerOrganizationDto(worker(8), 20L)));
    assertEquals(502, assertThrows(ApiException.class, () -> service.move("7", "10", "20")).getStatus());
  }

  @Test
  void fireRedirectsToWorkerStatusPatch() {
    HrService service = new HrService(answering(null));
    assertEquals(
        URI.create("https://localhost:8543/api/workers/5?status=FIRED"),
        service.fireLocation("5"));
  }
  @Test
  void remoteResultAndApplicationExceptionSurviveSerialization() throws Exception {
    MoveResultDto result = new MoveResultDto().worker(worker(7)).organizationFrom(10L).organizationTo(20L);
    assertEquals(result, roundTrip(result));
    ApiException error = ApiException.invalid("worker-id", "must be greater than 0");
    ApiException copy = (ApiException) roundTrip(error);
    assertEquals(error.getStatus(), copy.getStatus());
    assertEquals(error.getMessage(), copy.getMessage());
    assertEquals(error.getViolations(), copy.getViolations());
  }

  private static Object roundTrip(Object value) throws Exception {
    var bytes = new java.io.ByteArrayOutputStream();
    try (var output = new java.io.ObjectOutputStream(bytes)) {
      output.writeObject(value);
    }
    try (var input = new java.io.ObjectInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()))) {
      return input.readObject();
    }
  }
}

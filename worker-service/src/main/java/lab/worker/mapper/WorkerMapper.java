package lab.worker.mapper;

import org.springframework.stereotype.Component;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import lab.worker.api.model.CoordinatesDto;
import lab.worker.api.model.CountryDto;
import lab.worker.api.model.EyeColorDto;
import lab.worker.api.model.HairColorDto;
import lab.worker.api.model.LocationDto;
import lab.worker.api.model.PersonDto;
import lab.worker.api.model.PositionDto;
import lab.worker.api.model.StatusDto;
import lab.worker.api.model.WorkerDto;
import lab.worker.api.model.WorkerOrganizationDto;
import lab.worker.dto.LocationInput;
import lab.worker.dto.PersonInput;
import lab.worker.dto.WorkerInput;
import lab.worker.model.Coordinates;
import lab.worker.model.Location;
import lab.worker.model.Person;
import lab.worker.model.Worker;

@Component
public class WorkerMapper {
  public WorkerDto toDto(Worker w) {
    return new WorkerDto()
        .id(w.getId())
        .name(w.getName())
        .coordinates(
            new CoordinatesDto().x(w.getCoordinates().getX()).y(w.getCoordinates().getY()))
        .creationDate(utc(w.getCreationDate()))
        .salary(w.getSalary().floatValue())
        .endDate(utc(w.getEndDate()))
        .position(PositionDto.fromValue(w.getPosition().name()))
        .status(StatusDto.fromValue(w.getStatus().name()))
        .person(toDto(w.getPerson()));
  }

  public WorkerOrganizationDto toOrganizationDto(Worker w) {
    Long organizationId = w.getOrganization() == null ? null : w.getOrganization().getId();
    return new WorkerOrganizationDto().worker(toDto(w)).organizationId(organizationId);
  }

  public void apply(WorkerInput input, Worker w) {
    w.setName(input.name());
    w.setCoordinates(new Coordinates(input.coordinates().x(), input.coordinates().y()));
    w.setSalary(input.salary());
    w.setEndDate(utc(input.endDate()));
    w.setPosition(input.position());
    w.setStatus(input.status());
    w.setPerson(toEntity(input.person()));
  }

  private static PersonDto toDto(Person p) {
    Location l = p.getLocation();
    return new PersonDto()
        .passportID(p.getPassportID())
        .eyeColor(EyeColorDto.fromValue(p.getEyeColor().name()))
        .hairColor(HairColorDto.fromValue(p.getHairColor().name()))
        .nationality(p.getNationality() == null ? null : CountryDto.fromValue(p.getNationality().name()))
        .location(
            l == null
                ? null
                : new LocationDto().x(l.getX()).y(l.getY()).z(l.getZ()).name(l.getName()));
  }

  private static Person toEntity(PersonInput p) {
    LocationInput l = p.location();
    Location location = l == null ? null : new Location(l.x(), l.y(), l.z(), l.name());
    return new Person(p.passportID(), p.eyeColor(), p.hairColor(), p.nationality(), location);
  }

  private static OffsetDateTime utc(OffsetDateTime value) {
    return value == null ? null : value.withOffsetSameInstant(ZoneOffset.UTC);
  }
}

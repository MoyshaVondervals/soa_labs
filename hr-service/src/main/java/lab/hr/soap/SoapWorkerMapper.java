package lab.hr.soap;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import javax.xml.datatype.DatatypeFactory;
import javax.xml.datatype.XMLGregorianCalendar;
import lab.hr.api.model.WorkerDto;
import lab.hr.soap.v1.Coordinates;
import lab.hr.soap.v1.Country;
import lab.hr.soap.v1.EyeColor;
import lab.hr.soap.v1.HairColor;
import lab.hr.soap.v1.Location;
import lab.hr.soap.v1.Person;
import lab.hr.soap.v1.Position;
import lab.hr.soap.v1.Status;
import lab.hr.soap.v1.Worker;

final class SoapWorkerMapper {
  private SoapWorkerMapper() {}

  static Worker worker(WorkerDto source) {
    var worker = new Worker();
    worker.setId(source.getId());
    worker.setName(source.getName());
    var coordinates = new Coordinates();
    coordinates.setX(source.getCoordinates().getX());
    coordinates.setY(source.getCoordinates().getY());
    worker.setCoordinates(coordinates);
    worker.setCreationDate(date(source.getCreationDate()));
    worker.setSalary(source.getSalary());
    if (source.getEndDate() != null) worker.setEndDate(date(source.getEndDate()));
    worker.setPosition(Position.fromValue(source.getPosition().getValue()));
    worker.setStatus(Status.fromValue(source.getStatus().getValue()));

    var sourcePerson = source.getPerson();
    var person = new Person();
    person.setPassportID(sourcePerson.getPassportID());
    person.setEyeColor(EyeColor.fromValue(sourcePerson.getEyeColor().getValue()));
    person.setHairColor(HairColor.fromValue(sourcePerson.getHairColor().getValue()));
    if (sourcePerson.getNationality() != null)
      person.setNationality(Country.fromValue(sourcePerson.getNationality().getValue()));
    var sourceLocation = sourcePerson.getLocation();
    if (sourceLocation != null) {
      var location = new Location();
      location.setX(sourceLocation.getX());
      location.setY(sourceLocation.getY());
      location.setZ(sourceLocation.getZ());
      location.setName(sourceLocation.getName());
      person.setLocation(location);
    }
    worker.setPerson(person);
    return worker;
  }

  private static XMLGregorianCalendar date(OffsetDateTime value) {
    return DatatypeFactory.newDefaultInstance()
        .newXMLGregorianCalendar(value.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME));
  }
}

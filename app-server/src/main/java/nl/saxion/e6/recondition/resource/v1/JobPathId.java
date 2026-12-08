package nl.saxion.e6.recondition.resource.v1;

import jakarta.ws.rs.BadRequestException;

final class JobPathId {
  private JobPathId() {}

  static void validate(Long id) {
    if (id == null || id < 1 || id > 9007199254740991L)
      throw new BadRequestException("Job ID must be between 1 and 9007199254740991");
  }
}
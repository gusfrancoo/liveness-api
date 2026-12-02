package dev.gustavofranco.portfolio.modules.faces.client.response;

public record PythonFaceResponse(String status, Result result) {
  public record Result(String identifier) {}
}

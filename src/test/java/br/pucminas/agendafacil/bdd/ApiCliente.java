package br.pucminas.agendafacil.bdd;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;

import com.jayway.jsonpath.JsonPath;

/** Cliente HTTP mínimo para os cenários BDD chamarem a API real. */
public class ApiCliente {

	private final HttpClient http = HttpClient.newHttpClient();
	private final String baseUrl;

	public ApiCliente(String baseUrl) {
		this.baseUrl = baseUrl;
	}

	public Resposta get(String caminho) {
		return enviar(requisicao(caminho).GET().build());
	}

	public Resposta post(String caminho, String json) {
		return enviar(requisicao(caminho)
				.header("Content-Type", "application/json")
				.POST(BodyPublishers.ofString(json))
				.build());
	}

	public Resposta patch(String caminho) {
		return enviar(requisicao(caminho).method("PATCH", BodyPublishers.noBody()).build());
	}

	private HttpRequest.Builder requisicao(String caminho) {
		return HttpRequest.newBuilder(URI.create(baseUrl + caminho)).header("Accept", "application/json");
	}

	private Resposta enviar(HttpRequest req) {
		try {
			var res = http.send(req, BodyHandlers.ofString());
			return new Resposta(res.statusCode(), res.body());
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		}
	}

	public record Resposta(int status, String corpo) {

		public <T> T json(String caminho) {
			return JsonPath.read(corpo, caminho);
		}

		@Override
		public String toString() {
			return "HTTP " + status + " " + corpo;
		}

	}

}

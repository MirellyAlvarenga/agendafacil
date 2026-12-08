package br.pucminas.agendafacil.agendamento;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

/**
 * Regras de calendário do estabelecimento.
 * <ul>
 * <li>RN08: atendimento de segunda a sábado, das 08:00 às 18:00. O serviço precisa
 * <b>terminar</b> até as 18:00.</li>
 * <li>RN09: o início deve cair em múltiplos de 30 minutos (08:00, 08:30, ...).</li>
 * </ul>
 */
@Component
public class HorarioFuncionamento {

	public static final LocalTime ABERTURA = LocalTime.of(8, 0);
	public static final LocalTime FECHAMENTO = LocalTime.of(18, 0);
	public static final int SLOT_MINUTOS = 30;

	/** RN08: não há atendimento aos domingos. */
	public boolean atendeNo(LocalDate data) {
		return data.getDayOfWeek() != DayOfWeek.SUNDAY;
	}

	/** RN09: minutos múltiplos de 30, sem segundos nem frações. */
	public boolean inicioNoSlot(LocalDateTime inicio) {
		return inicio.getMinute() % SLOT_MINUTOS == 0 && inicio.getSecond() == 0 && inicio.getNano() == 0;
	}

	/** RN08: dia de atendimento, começa a partir das 08:00 e termina até as 18:00 do mesmo dia. */
	public boolean dentroDoExpediente(LocalDateTime inicio, LocalDateTime fim) {
		LocalDate dia = inicio.toLocalDate();
		return atendeNo(dia)
				&& !inicio.toLocalTime().isBefore(ABERTURA)
				&& !fim.isAfter(dia.atTime(FECHAMENTO));
	}

	/**
	 * Todos os inícios possíveis no dia para um serviço com a duração informada,
	 * respeitando RN08 e RN09 (ainda sem considerar conflitos nem o horário atual).
	 */
	public List<LocalDateTime> slotsDoDia(LocalDate data, int duracaoMinutos) {
		List<LocalDateTime> slots = new ArrayList<>();
		if (!atendeNo(data)) {
			return slots;
		}
		LocalDateTime limite = data.atTime(FECHAMENTO);
		for (LocalDateTime inicio = data.atTime(ABERTURA);
				!inicio.plusMinutes(duracaoMinutos).isAfter(limite);
				inicio = inicio.plusMinutes(SLOT_MINUTOS)) {
			slots.add(inicio);
		}
		return slots;
	}

}

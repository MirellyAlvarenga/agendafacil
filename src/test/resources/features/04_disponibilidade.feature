# language: pt
Funcionalidade: Consultar disponibilidade de horários (RF05)
  Como cliente do AgendaFácil
  Quero ver os horários livres de um dia para um serviço
  Para escolher um horário que não gere conflito

  Contexto:
    Dado que o momento atual é "2026-12-14T09:10"

  @RF05 @RN04 @regra-de-negocio
  Cenário: Horários ocupados não aparecem, considerando a duração do serviço
    Dado que existe um agendamento confirmado do serviço "Corte" para "2026-12-15T10:00"
    Quando o cliente consulta os horários disponíveis do serviço "Coloração" em "2026-12-15"
    Então o sistema deve responder com status 200
    E os horários disponíveis devem incluir:
      | 2026-12-15T08:00 |
      | 2026-12-15T08:30 |
      | 2026-12-15T10:30 |
      | 2026-12-15T16:30 |
    E os horários disponíveis não devem incluir:
      | 2026-12-15T09:00 |
      | 2026-12-15T09:30 |
      | 2026-12-15T10:00 |
      | 2026-12-15T17:00 |

  @RF05 @RN03
  Cenário: No dia atual, só aparecem horários futuros
    Quando o cliente consulta os horários disponíveis do serviço "Corte" em "2026-12-14"
    Então o primeiro horário disponível deve ser "2026-12-14T09:30"
    E o último horário disponível deve ser "2026-12-14T17:30"

  @RF05 @RN08
  Cenário: Domingo não tem horários disponíveis
    Quando o cliente consulta os horários disponíveis do serviço "Corte" em "2026-12-20"
    Então o sistema deve responder com status 200
    E não deve haver horários disponíveis

  @RF05 @RN03 @falha
  Cenário: Não consultar disponibilidade de data passada
    Quando o cliente consulta os horários disponíveis do serviço "Corte" em "2026-12-13"
    Então o sistema deve rejeitar a solicitação com status 400 e erro "DATA_PASSADA"

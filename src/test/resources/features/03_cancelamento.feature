# language: pt
Funcionalidade: Cancelar agendamento (RF04)
  Como cliente do AgendaFácil
  Quero cancelar um agendamento
  Para liberar o horário quando não puder comparecer

  Contexto:
    Dado que o momento atual é "2026-12-14T09:10"

  @RF04 @RN05 @RN06 @regra-de-negocio
  Cenário: Cancelar agendamento libera o horário
    Dado que existe um agendamento confirmado do serviço "Corte" para "2026-12-15T10:00"
    Quando o cliente solicita o cancelamento desse agendamento
    Então o status do agendamento deve ser "CANCELADO"
    E o horário "2026-12-15T10:00" deve estar disponível para o serviço "Corte"
    E outro cliente deve conseguir agendar o serviço "Corte" para "2026-12-15T10:00"

  @RF04 @RN05 @falha
  Cenário: Não permitir cancelar um agendamento já cancelado
    Dado que existe um agendamento cancelado do serviço "Corte" para "2026-12-15T10:00"
    Quando o cliente solicita o cancelamento desse agendamento
    Então o sistema deve rejeitar a solicitação com status 409 e erro "AGENDAMENTO_JA_CANCELADO"
    E a mensagem deve ser "Agendamento já cancelado"

  @RF04 @RN05 @falha
  Cenário: Não permitir cancelar um agendamento inexistente
    Quando o cliente solicita o cancelamento do agendamento de id 999
    Então o sistema deve rejeitar a solicitação com status 404 e erro "AGENDAMENTO_NAO_ENCONTRADO"

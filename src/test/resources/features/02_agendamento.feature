# language: pt
Funcionalidade: Realizar agendamento (RF02)
  Como cliente do AgendaFácil
  Quero agendar um serviço em uma data e horário
  Para garantir meu atendimento sem conflitos com outros clientes

  Contexto:
    Dado que o momento atual é "2026-12-14T09:10"

  @RF02 @sucesso
  Cenário: Agendamento realizado com sucesso
    Dado que existe o serviço "Corte" com duração de 30 minutos
    E que o horário "2026-12-15T10:00" está disponível para o serviço "Corte"
    Quando o cliente "Ana Souza" solicita um agendamento do serviço "Corte" para "2026-12-15T10:00"
    Então o sistema deve confirmar o agendamento
    E o agendamento deve terminar em "2026-12-15T10:30"
    E o horário "2026-12-15T10:00" não deve estar mais disponível para o serviço "Corte"

  @RF02 @RN04 @regra-de-negocio
  Cenário: Impedir agendamento em horário ocupado
    Dado que existe um agendamento confirmado do serviço "Corte" para "2026-12-15T10:00"
    Quando o cliente "Bruno Lima" solicita um agendamento do serviço "Corte" para "2026-12-15T10:00"
    Então o sistema deve rejeitar a solicitação com status 409 e erro "HORARIO_INDISPONIVEL"
    E a mensagem deve ser "O horário solicitado não está disponível"
    E deve existir apenas 1 agendamento gravado

  @RF02 @RN04 @regra-de-negocio
  Esquema do Cenário: Conflito de horário considera a duração dos serviços
    Dado que existe um agendamento confirmado do serviço "Corte" para "2026-12-15T10:00"
    Quando o cliente "Carla Dias" solicita um agendamento do serviço "<servico>" para "<dataHora>"
    Então o sistema deve responder com status <status>

    Exemplos:
      | servico   | dataHora         | status | situação                                     |
      | Barba     | 2026-12-15T10:00 | 409    | mesmo horário, outro serviço                 |
      | Coloração | 2026-12-15T09:00 | 409    | Coloração 09:00-10:30 invade o Corte         |
      | Coloração | 2026-12-15T09:30 | 409    | começa antes e termina depois do Corte       |
      | Corte     | 2026-12-15T10:30 | 201    | começa exatamente quando o Corte termina     |
      | Coloração | 2026-12-15T08:30 | 201    | termina exatamente quando o Corte começa     |

  @RF02 @RN03 @falha
  Cenário: Rejeitar agendamento em data passada
    Quando o cliente "Ana Souza" solicita um agendamento do serviço "Corte" para "2026-12-14T08:00"
    Então o sistema deve rejeitar a solicitação com status 400 e erro "DATA_PASSADA"
    E nenhum agendamento deve ter sido gravado

  @RF02 @RN08 @RN09 @falha
  Esquema do Cenário: Rejeitar agendamento fora do expediente ou fora dos intervalos de 30 minutos
    Quando o cliente "Ana Souza" solicita um agendamento do serviço "<servico>" para "<dataHora>"
    Então o sistema deve rejeitar a solicitação com status 400 e erro "<erro>"

    Exemplos:
      | servico   | dataHora         | erro                 | motivo                                  |
      | Corte     | 2026-12-15T07:30 | FORA_DO_EXPEDIENTE   | antes da abertura                       |
      | Coloração | 2026-12-15T17:00 | FORA_DO_EXPEDIENTE   | terminaria às 18:30, após o fechamento  |
      | Corte     | 2026-12-20T10:00 | FORA_DO_EXPEDIENTE   | domingo                                 |
      | Corte     | 2026-12-15T10:15 | HORARIO_FORA_DO_SLOT | não é múltiplo de 30 minutos            |

  @RF02 @RN01 @falha
  Cenário: Rejeitar agendamento com dados do cliente inválidos
    Quando um cliente envia um agendamento com nome "A" e contato "123" para o serviço "Corte" em "2026-12-15T10:00"
    Então o sistema deve rejeitar a solicitação com status 400 e erro "VALIDACAO"
    E os campos inválidos devem ser:
      | clienteContato |
      | clienteNome    |
    E nenhum agendamento deve ter sido gravado

  @RF02 @RN02 @falha
  Cenário: Rejeitar agendamento de serviço não cadastrado
    Quando o cliente "Ana Souza" solicita um agendamento do serviço de id 999 para "2026-12-15T10:00"
    Então o sistema deve rejeitar a solicitação com status 404 e erro "SERVICO_NAO_ENCONTRADO"
    E a mensagem deve ser "Serviço não encontrado"

# language: pt
Funcionalidade: Consultar serviços disponíveis (RF01)
  Como cliente do AgendaFácil
  Quero ver os serviços oferecidos com preço e duração
  Para escolher o que vou agendar

  @RF01 @sucesso
  Cenário: Listar os serviços cadastrados
    Quando o cliente consulta os serviços disponíveis
    Então o sistema deve responder com status 200
    E devem ser listados os serviços:
      | nome          | duracaoMinutos | preco  |
      | Corte         | 30             | 40.00  |
      | Barba         | 30             | 30.00  |
      | Corte + Barba | 60             | 65.00  |
      | Coloração     | 90             | 120.00 |

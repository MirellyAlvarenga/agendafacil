-- Serviços iniciais do AgendaFácil (RF01).
-- Durações múltiplas de 30 min, coerentes com a RN09 (início em slots de 30 min).
INSERT INTO servico (nome, descricao, preco, duracao_minutos) VALUES
    ('Corte',         'Corte de cabelo masculino ou feminino',      40.00,  30),
    ('Barba',         'Barba feita com navalha e toalha quente',    30.00,  30),
    ('Corte + Barba', 'Combo de corte de cabelo e barba',           65.00,  60),
    ('Coloração',     'Coloração completa dos cabelos',            120.00,  90);

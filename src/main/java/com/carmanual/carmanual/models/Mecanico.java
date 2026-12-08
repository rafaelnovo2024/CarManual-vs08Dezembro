package com.carmanual.carmanual.models;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.Instant;

@Entity
@Table(name = "mecanico")
@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
public class Mecanico {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String nome;

    private String email;
    private String especialidade;
    private String cnpj;
    private String telefone;
    private String endereco;
    private String certificadoStatus = "pendente";
    private Double avaliacaoMedia = 0.0;
    @Column(name = "pagamento_em_dia", nullable = false)
    private boolean pagamentoEmDia;
    @Column(name = "data_ultimo_pagamento")
    private Instant dataUltimoPagamento;

    @ManyToOne
    @JoinColumn(name = "id_plan")
    private Plano plano;

}

package com.example.apiviacep;

import com.google.firebase.firestore.Exclude;

public class ConsultaClima {
    @Exclude
    public String id;
    public long timestamp;
    public String dataHora;
    public double latitude;
    public double longitude;
    public double temperatura;
    public double sensacao;
    public String condicao;
    public double vento;
    public String observacao;
    public boolean favorito;
}

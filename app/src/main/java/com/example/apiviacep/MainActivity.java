package com.example.apiviacep;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.gson.Gson;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private FusedLocationProviderClient fused;
    private FirebaseFirestore db;
    private ConsultaAdapter adapter;

    private TextView tvLocalizacao, tvClima;
    private EditText etObservacao;
    private CheckBox cbFavorito, cbSoFavoritas;
    private Button btnSalvar;

    private Double latitude, longitude;
    private ConsultaClima atual;
    private ConsultaClima editando;

    private final ActivityResultLauncher<String[]> permissaoLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                boolean concedida = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_FINE_LOCATION))
                        || Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_COARSE_LOCATION));
                if (concedida) {
                    capturarLocalizacao();
                } else {
                    tvLocalizacao.setText("Localização: permissão negada");
                    Toast.makeText(this, "Sem permissão de localização, não dá pra consultar o clima do local.", Toast.LENGTH_LONG).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        fused = LocationServices.getFusedLocationProviderClient(this);
        db = FirebaseFirestore.getInstance();

        tvLocalizacao = findViewById(R.id.tvLocalizacao);
        tvClima = findViewById(R.id.tvClima);
        etObservacao = findViewById(R.id.etObservacao);
        cbFavorito = findViewById(R.id.cbFavorito);
        cbSoFavoritas = findViewById(R.id.cbSoFavoritas);
        btnSalvar = findViewById(R.id.btnSalvar);
        ListView lvConsultas = findViewById(R.id.lvConsultas);

        adapter = new ConsultaAdapter(this, new ArrayList<>());
        lvConsultas.setAdapter(adapter);

        ((Button) findViewById(R.id.btnLocalizar)).setOnClickListener(v -> localizar());
        ((Button) findViewById(R.id.btnConsultar)).setOnClickListener(v -> consultarClima());
        btnSalvar.setOnClickListener(v -> salvar());
        cbSoFavoritas.setOnCheckedChangeListener((b, marcado) -> carregarLista());

        lvConsultas.setOnItemClickListener((parent, view, position, id) -> carregarParaEdicao(adapter.getItem(position)));
        lvConsultas.setOnItemLongClickListener((parent, view, position, id) -> {
            confirmarExclusao(adapter.getItem(position));
            return true;
        });

        carregarLista();
    }

    private void localizar() {
        boolean temPermissao = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        if (temPermissao) {
            capturarLocalizacao();
        } else {
            permissaoLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION});
        }
    }

    @SuppressWarnings("MissingPermission")
    private void capturarLocalizacao() {
        tvLocalizacao.setText("Localização: buscando...");
        fused.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener(loc -> {
                    if (loc == null) {
                        tvLocalizacao.setText("Localização: indisponível");
                        Toast.makeText(this, "Não consegui a localização. Ligue o GPS e tente de novo.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    latitude = loc.getLatitude();
                    longitude = loc.getLongitude();
                    tvLocalizacao.setText(String.format(Locale.US, "Localização: lat %.5f, lon %.5f", latitude, longitude));
                })
                .addOnFailureListener(e -> Toast.makeText(this, "Falha ao obter localização: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    private void consultarClima() {
        if (latitude == null || longitude == null) {
            Toast.makeText(this, "Capture a localização primeiro (botão Localizar).", Toast.LENGTH_SHORT).show();
            return;
        }
        final double lat = latitude;
        final double lon = longitude;
        tvClima.setText("Clima: consultando...");

        new Thread(() -> {
            try {
                URL url = new URL(String.format(Locale.US,
                        "https://api.open-meteo.com/v1/forecast?latitude=%.5f&longitude=%.5f"
                                + "&current=temperature_2m,apparent_temperature,weather_code,wind_speed_10m&timezone=auto",
                        lat, lon));
                HttpURLConnection conexao = (HttpURLConnection) url.openConnection();
                conexao.setRequestMethod("GET");
                conexao.setConnectTimeout(8000);
                conexao.setReadTimeout(8000);
                if (conexao.getResponseCode() != 200) {
                    throw new RuntimeException("HTTP " + conexao.getResponseCode());
                }
                BufferedReader in = new BufferedReader(new InputStreamReader(conexao.getInputStream()));
                StringBuilder json = new StringBuilder();
                String linha;
                while ((linha = in.readLine()) != null) {
                    json.append(linha);
                }
                in.close();

                OpenMeteoResposta resp = new Gson().fromJson(json.toString(), OpenMeteoResposta.class);
                if (resp == null || resp.current == null) {
                    throw new RuntimeException("resposta sem dados");
                }

                ConsultaClima c = new ConsultaClima();
                c.latitude = lat;
                c.longitude = lon;
                c.temperatura = resp.current.temperatura;
                c.sensacao = resp.current.sensacao;
                c.condicao = descricaoDoCodigo(resp.current.codigo);
                c.vento = resp.current.vento;

                runOnUiThread(() -> {
                    atual = c;
                    tvClima.setText(String.format(Locale.US,
                            "Temperatura: %.1f°C | Sensação: %.1f°C\nCondição: %s | Vento: %.1f km/h",
                            c.temperatura, c.sensacao, c.condicao, c.vento));
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    tvClima.setText("Clima: falha na consulta");
                    Toast.makeText(this, "Falha ao consultar o clima. Verifique a internet. (" + e.getMessage() + ")", Toast.LENGTH_LONG).show();
                });
            }
        }).start();
    }

    private String descricaoDoCodigo(int codigo) {
        if (codigo == 0) return "Céu limpo";
        if (codigo <= 3) return "Parcialmente nublado";
        if (codigo == 45 || codigo == 48) return "Nevoeiro";
        if (codigo >= 51 && codigo <= 57) return "Garoa";
        if (codigo >= 61 && codigo <= 67) return "Chuva";
        if (codigo >= 71 && codigo <= 77) return "Neve";
        if (codigo >= 80 && codigo <= 82) return "Pancadas de chuva";
        if (codigo >= 95) return "Tempestade";
        return "Código " + codigo;
    }

    private void salvar() {
        String obs = etObservacao.getText().toString().trim();
        if (obs.isEmpty()) {
            etObservacao.setError("Digite uma observação");
            return;
        }
        if (editando != null) {
            db.collection("consultas").document(editando.id)
                    .update("observacao", obs, "favorito", cbFavorito.isChecked())
                    .addOnSuccessListener(v -> {
                        Toast.makeText(this, "Consulta atualizada.", Toast.LENGTH_SHORT).show();
                        limparFormulario();
                        carregarLista();
                    })
                    .addOnFailureListener(e -> Toast.makeText(this, "Erro ao atualizar: " + e.getMessage(), Toast.LENGTH_LONG).show());
        } else {
            if (atual == null) {
                Toast.makeText(this, "Consulte o clima antes de salvar.", Toast.LENGTH_SHORT).show();
                return;
            }
            Date agora = new Date();
            atual.timestamp = agora.getTime();
            atual.dataHora = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(agora);
            atual.observacao = obs;
            atual.favorito = cbFavorito.isChecked();
            db.collection("consultas").add(atual)
                    .addOnSuccessListener(ref -> {
                        Toast.makeText(this, "Consulta salva.", Toast.LENGTH_SHORT).show();
                        limparFormulario();
                        carregarLista();
                    })
                    .addOnFailureListener(e -> Toast.makeText(this, "Erro ao salvar: " + e.getMessage(), Toast.LENGTH_LONG).show());
        }
    }

    private void carregarParaEdicao(ConsultaClima c) {
        editando = c;
        tvLocalizacao.setText(String.format(Locale.US, "Localização: lat %.5f, lon %.5f (%s)", c.latitude, c.longitude, c.dataHora));
        tvClima.setText(String.format(Locale.US,
                "Temperatura: %.1f°C | Sensação: %.1f°C\nCondição: %s | Vento: %.1f km/h",
                c.temperatura, c.sensacao, c.condicao, c.vento));
        etObservacao.setText(c.observacao);
        cbFavorito.setChecked(c.favorito);
        btnSalvar.setText("Atualizar");
    }

    private void confirmarExclusao(ConsultaClima c) {
        new AlertDialog.Builder(this)
                .setTitle("Excluir consulta")
                .setMessage("Excluir a consulta de " + c.dataHora + "?")
                .setPositiveButton("Sim", (d, w) -> db.collection("consultas").document(c.id).delete()
                        .addOnSuccessListener(v -> {
                            if (editando != null && editando.id.equals(c.id)) limparFormulario();
                            carregarLista();
                            Toast.makeText(this, "Consulta excluída.", Toast.LENGTH_SHORT).show();
                        })
                        .addOnFailureListener(e -> Toast.makeText(this, "Erro ao excluir: " + e.getMessage(), Toast.LENGTH_LONG).show()))
                .setNegativeButton("Não", null)
                .show();
    }

    private void limparFormulario() {
        editando = null;
        atual = null;
        etObservacao.setText("");
        cbFavorito.setChecked(false);
        btnSalvar.setText("Salvar");
        tvClima.setText("Clima: sem consulta");
    }

    private void carregarLista() {
        db.collection("consultas").orderBy("timestamp", Query.Direction.DESCENDING).get()
                .addOnSuccessListener(snap -> {
                    List<ConsultaClima> lista = new ArrayList<>();
                    for (DocumentSnapshot doc : snap.getDocuments()) {
                        ConsultaClima c = doc.toObject(ConsultaClima.class);
                        if (c == null) continue;
                        c.id = doc.getId();
                        if (cbSoFavoritas.isChecked() && !c.favorito) continue;
                        lista.add(c);
                    }
                    adapter.clear();
                    adapter.addAll(lista);
                    adapter.notifyDataSetChanged();
                })
                .addOnFailureListener(e -> Toast.makeText(this, "Erro ao carregar a lista: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }
}

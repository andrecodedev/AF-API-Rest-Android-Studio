package com.example.apiviacep;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;
import java.util.Locale;

public class ConsultaAdapter extends ArrayAdapter<ConsultaClima> {

    public ConsultaAdapter(Context context, List<ConsultaClima> lista) {
        super(context, 0, lista);
    }

    @NonNull
    @Override
    public View getView(int position, @Nullable View convertView, @NonNull ViewGroup parent) {
        if (convertView == null) {
            convertView = LayoutInflater.from(getContext()).inflate(R.layout.item_consulta, parent, false);
        }
        ConsultaClima c = getItem(position);
        TextView titulo = convertView.findViewById(R.id.tvItemTitulo);
        TextView coord = convertView.findViewById(R.id.tvItemCoord);
        TextView obs = convertView.findViewById(R.id.tvItemObs);

        titulo.setText(String.format(Locale.US, "%s%s | %.1f°C | %s",
                c.favorito ? "★ " : "", c.dataHora, c.temperatura, c.condicao));
        coord.setText(String.format(Locale.US, "Lat %.5f, Lon %.5f", c.latitude, c.longitude));
        obs.setText("Obs: " + c.observacao);
        return convertView;
    }
}

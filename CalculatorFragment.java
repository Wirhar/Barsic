package com.my.rnbarsic;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.cardview.widget.CardView;
import androidx.fragment.app.Fragment;

public class CalculatorFragment extends Fragment {

  private ParserLogger logger;

  @Override
  public View onCreateView(LayoutInflater inflater, ViewGroup container,
      Bundle savedInstanceState) {
    View view = inflater.inflate(R.layout.page_calculator, container, false);

    try {
      logger = new ParserLogger(requireContext(), "CalculatorFragment");
      logger.log("CalculatorFragment created");
    } catch (Exception e) {
      e.printStackTrace();
    }

    // Обычный калькулятор
    CardView cardCalculator = view.findViewById(R.id.cardCalculator);
    if (cardCalculator != null) {
      cardCalculator.setOnClickListener(v -> {
        try {
          if (logger != null)
            logger.log("Opening calculator activity");
          Intent intent = new Intent(requireContext(), MAS_CalculatorActivity.class);
          startActivity(intent);
        } catch (Exception e) {
          e.printStackTrace();
          Toast.makeText(requireContext(), "Ошибка открытия калькулятора", Toast.LENGTH_SHORT)
              .show();
        }
      });
    }

    // Калькулятор рабочего времени
    CardView cardWorkTime = view.findViewById(R.id.cardWorkTime);
    if (cardWorkTime != null) {
      cardWorkTime.setOnClickListener(v -> {
        try {
          if (logger != null)
            logger.log("Opening work time calculator");
          Intent intent = new Intent(requireContext(), MAS_WorkTimeCalculatorActivity.class);
          startActivity(intent);
        } catch (Exception e) {
          e.printStackTrace();
          Toast.makeText(requireContext(), "Ошибка открытия калькулятора времени",
              Toast.LENGTH_SHORT).show();
        }
      });
    }

    // Технические калькуляторы
    CardView cardTechnical = view.findViewById(R.id.cardTechnical);
    if (cardTechnical != null) {
      cardTechnical.setOnClickListener(v -> {
        try {
          if (logger != null)
            logger.log("Opening technical calculators");
          showTechnicalCalculatorDialog();
        } catch (Exception e) {
          e.printStackTrace();
          Toast.makeText(requireContext(), "Ошибка открытия технических калькуляторов",
              Toast.LENGTH_SHORT).show();
        }
      });
    }

    // Конвертеры
    CardView cardConverters = view.findViewById(R.id.cardConverters);
    if (cardConverters != null) {
      cardConverters.setOnClickListener(v -> {
        try {
          if (logger != null)
            logger.log("Opening converters");
          showConvertersDialog();
        } catch (Exception e) {
          e.printStackTrace();
          Toast.makeText(requireContext(), "Ошибка открытия конвертеров", Toast.LENGTH_SHORT)
              .show();
        }
      });
    }

    return view;
  }

  private void showTechnicalCalculatorDialog() {
    String[] calculators = { "⚡ Расчёт параметров двигателя", "🔌 Расчёт сечения кабеля",
        "💡 Расчёт освещения" };

    new androidx.appcompat.app.AlertDialog.Builder(requireContext())
        .setTitle("📐 Технические калькуляторы").setItems(calculators, (dialog, which) -> {
          switch (which) {
            case 0:
              try {
                if (logger != null)
                  logger.log("Opening motor current calculator");
                Intent intent = new Intent(requireContext(),
                    MAS_MotorCurrentCalculatorActivity.class);
                startActivity(intent);
              } catch (Exception e) {
                e.printStackTrace();
                Toast.makeText(requireContext(), "Ошибка открытия калькулятора тока",
                    Toast.LENGTH_SHORT).show();
              }
              break;
            case 1:
              try {
                if (logger != null)
                  logger.log("Opening cable calculator");
                Intent intent = new Intent(requireContext(), MAS_CableCalculatorActivity.class);
                startActivity(intent);
              } catch (Exception e) {
                e.printStackTrace();
                Toast.makeText(requireContext(), "Ошибка открытия калькулятора сечения",
                    Toast.LENGTH_SHORT).show();
              }
              break;
            case 2:
              try {
                if (logger != null)
                  logger.log("Opening lighting calculator");
                Intent intent = new Intent(requireContext(), MAS_LightingCalculatorActivity.class);
                startActivity(intent);
              } catch (Exception e) {
                e.printStackTrace();
                Toast.makeText(requireContext(), "Ошибка открытия калькулятора освещения",
                    Toast.LENGTH_SHORT).show();
              }
              break;
          }
        }).setNegativeButton("Отмена", null).show();
  }

  private void showConvertersDialog() {
    String[] converters = { "🔄 Конвертер систем счисления", "📐 Конвертер дробей",
        "📏 Конвертер единиц измерения" };

    new androidx.appcompat.app.AlertDialog.Builder(requireContext()).setTitle("🔄 Конвертеры")
        .setItems(converters, (dialog, which) -> {
          switch (which) {
            case 0:
              try {
                if (logger != null)
                  logger.log("Opening base converter");
                Intent intent = new Intent(requireContext(), MAS_BaseConverterActivity.class);
                startActivity(intent);
              } catch (Exception e) {
                e.printStackTrace();
                Toast.makeText(requireContext(), "Ошибка открытия конвертера", Toast.LENGTH_SHORT)
                    .show();
              }
              break;
            case 1:
              try {
                if (logger != null)
                  logger.log("Opening fraction converter");
                Intent intent = new Intent(requireContext(), MAS_FractionConverterActivity.class);
                startActivity(intent);
              } catch (Exception e) {
                e.printStackTrace();
                Toast.makeText(requireContext(), "Ошибка открытия конвертера дробей",
                    Toast.LENGTH_SHORT).show();
              }
              break;
            case 2:
              try {
                if (logger != null)
                  logger.log("Opening unit converter");
                Intent intent = new Intent(requireContext(), MAS_UnitConverterActivity.class);
                startActivity(intent);
              } catch (Exception e) {
                e.printStackTrace();
                Toast.makeText(requireContext(), "Ошибка открытия конвертера единиц",
                    Toast.LENGTH_SHORT).show();
              }
              break;
            case 3:
              Toast.makeText(requireContext(), "В разработке...", Toast.LENGTH_SHORT).show();
              break;
          }
        }).setNegativeButton("Отмена", null).show();
  }

  @Override
  public void onDestroyView() {
    super.onDestroyView();
    if (logger != null) {
      try {
        logger.close();
      } catch (Exception e) {
        e.printStackTrace();
      }
      logger = null;
    }
  }
}
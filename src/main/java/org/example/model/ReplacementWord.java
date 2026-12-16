package org.example.model;

import org.apache.poi.xwpf.usermodel.*;

import org.apache.poi.xwpf.usermodel.*;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

public class ReplacementWord {
    private String worldReplace;
    private String worldReplacement;
    private final StringBuilder result = new StringBuilder();
    private ArrayList<File> openFile = new ArrayList<>();

    public String getResult(String worldReplace, String worldReplacement) {
        setWorldReplace(worldReplace);
        setWorldReplacement(worldReplacement);
        setResult();
        return result.toString();
    }

    private void setOpenFile() {
        this.openFile = new Files().getFiles(".docx", false);
    }

    private void setWorldReplace(String worldReplace) {
        this.worldReplace = worldReplace;
    }

    private void setWorldReplacement(String worldReplacement) {
        this.worldReplacement = worldReplacement;
    }

    private void replace() {
        result.setLength(0);
        for (File file : openFile) {
            int amount = 0;
            String nameFile = file.getName();

            try (XWPFDocument workbook = new XWPFDocument(new FileInputStream(file))) {
                // 1. Обычные параграфы документа
                for (XWPFParagraph paragraph : workbook.getParagraphs()) {
                    amount += processParagraphRuns(paragraph);
                }

                // 2. Таблицы в теле документа (включая вложенные)
                amount += processTables(workbook.getTables());

                // 3. Верхние колонтитулы (параграфы + таблицы внутри них)
                for (XWPFHeader header : workbook.getHeaderList()) {
                    amount += processHeaderFooter(header);
                }

                // 4. Нижние колонтитулы (параграфы + таблицы внутри них)
                for (XWPFFooter footer : workbook.getFooterList()) {
                    amount += processHeaderFooter(footer);
                }

                try (FileOutputStream writeFile = new FileOutputStream(file)) {
                    workbook.write(writeFile);
                }

                result.append(switch (amount) {
                    case 0 -> "В файле \"" + nameFile + "\" отсутствуют совпадения.\n";
                    case 1, 21, 31, 41 -> "В файле \"" + nameFile + "\" выполнена " + amount + " замена.\n";
                    case 2, 3, 4, 22, 23, 24 -> "В файле \"" + nameFile + "\" выполнено " + amount + " замены.\n";
                    default -> "В файле \"" + nameFile + "\" выполнено " + amount + " замен.\n";
                });
            } catch (Exception e) {
                result.append("В файле \"")
                        .append(nameFile)
                        .append("\" произошла ошибка: ")
                        .append(e.getMessage())
                        .append("\nПроверьте файл.\n");
            }
        }
    }

    // Логика замены в параграфах (работает и для основного текста, и для таблиц, и для колонтитулов)
    private int processParagraphRuns(XWPFParagraph paragraph) {
        List<XWPFRun> runs = paragraph.getRuns();
        if (runs == null || runs.isEmpty()) {
            return 0;
        }

        int count = 0;
        int scanFrom = 0; // позиция в текущем тексте параграфа, с которой продолжаем поиск

        while (true) {
            // 1. Склеиваем тексты всех ранов и запоминаем, где начинается каждый
            StringBuilder full = new StringBuilder();
            List<Integer> start = new ArrayList<>();
            for (XWPFRun run : runs) {
                start.add(full.length());
                String t = run.text();
                full.append(t == null ? "" : t);
            }
            start.add(full.length());
            String text = full.toString();

            // 2. Ищем совпадение по всему тексту параграфа
            int idx = text.indexOf(worldReplace, scanFrom);
            if (idx < 0) {
                break;
            }
            count++;
            int end = idx + worldReplace.length();

            // 3. Находим раны, которые затронуло совпадение
            int first = -1, last = -1;
            for (int i = 0; i < runs.size(); i++) {
                if (start.get(i) <= idx && idx < start.get(i + 1)) {
                    first = i;
                }
                if (start.get(i) < end && end <= start.get(i + 1)) {
                    last = i;
                }
            }

            // 4. Склеиваем текст этих ранов, делаем замену и раскладываем обратно
            StringBuilder merged = new StringBuilder();
            for (int i = first; i <= last; i++) {
                merged.append(runs.get(i).text() == null ? "" : runs.get(i).text());
            }
            int relIdx = idx - start.get(first);
            int relEnd = relIdx + worldReplace.length();
            String newText = merged.substring(0, relIdx)
                    + worldReplacement
                    + merged.substring(relEnd);

            runs.get(first).setText(newText, 0);
            for (int i = first + 1; i <= last; i++) {
                runs.get(i).setText("", 0);
            }

            // 5. Продолжаем поиск уже по обновлённому тексту
            scanFrom = idx + worldReplacement.length();
        }
        return count;
    }

    private void setResult() {
        result.setLength(0);
        openFile.clear();
        setOpenFile();
        if (openFile.isEmpty()) {
            result.append("Не выбран файл.\n");
        } else {
            replace();
        }
    }

    // Обход колонтитула (верхнего или нижнего): параграфы + таблицы внутри
    private int processHeaderFooter(XWPFHeaderFooter hf) {
        int count = 0;
        for (XWPFParagraph p : hf.getParagraphs()) {
            count += processParagraphRuns(p);
        }
        count += processTables(hf.getTables());
        return count;
    }

    // Обход таблиц с поддержкой вложенных таблиц
    private int processTables(List<XWPFTable> tables) {
        int count = 0;
        for (XWPFTable table : tables) {
            for (XWPFTableRow row : table.getRows()) {
                for (XWPFTableCell cell : row.getTableCells()) {
                    for (XWPFParagraph p : cell.getParagraphs()) {
                        count += processParagraphRuns(p);
                    }
                    count += processTables(cell.getTables()); // вложенные таблицы
                }
            }
        }
        return count;
    }

}

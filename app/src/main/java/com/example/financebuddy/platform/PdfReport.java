package com.example.financebuddy.platform;

import android.graphics.Paint;
import android.graphics.pdf.PdfDocument;
import com.example.financebuddy.data.ReportExporter;
import java.io.IOException;
import java.io.OutputStream;
import java.util.List;

/** Draws the report's printable lines onto A4 PDF pages (layout decided by ReportExporter). */
public final class PdfReport {
    private PdfReport() {}
    public static void write(OutputStream stream, String csv) throws IOException {
        PdfDocument document = new PdfDocument();
        try {
            Paint paint = new Paint(); paint.setTextSize(10);
            List<List<String>> pages = ReportExporter.pages(ReportExporter.printLines(csv));
            for (int n = 0; n < pages.size(); n++) {
                PdfDocument.Page page = document.startPage(new PdfDocument.PageInfo.Builder(ReportExporter.PAGE_WIDTH, ReportExporter.PAGE_HEIGHT, n + 1).create());
                int y = ReportExporter.FIRST_LINE_Y;
                for (String line : pages.get(n)) { page.getCanvas().drawText(line, ReportExporter.MARGIN_LEFT, y, paint); y += ReportExporter.LINE_HEIGHT; }
                document.finishPage(page);
            }
            document.writeTo(stream);
        } finally { document.close(); }
    }
}

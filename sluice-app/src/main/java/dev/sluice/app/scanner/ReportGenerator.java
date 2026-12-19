package dev.sluice.app.scanner;

import dev.sluice.api.scanner.ScanIssue;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Generates HTML and XML scan reports from a list of issues. */
public final class ReportGenerator {
    private ReportGenerator() {}

    public static void writeHtml(List<ScanIssue> issues, Path output) throws IOException {
        var bySeverity = issues.stream().collect(Collectors.groupingBy(ScanIssue::severity));
        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html><head><meta charset=\"utf-8\">");
        html.append("<title>Sluice Scan Report</title>");
        html.append("<style>");
        html.append("body{font-family:sans-serif;margin:2em;background:#1e1e1e;color:#ccc}");
        html.append("h1{color:#4fc3f7}h2{color:#81c784;border-bottom:1px solid #444;padding-bottom:.3em}");
        html.append("table{border-collapse:collapse;width:100%;margin-bottom:2em}");
        html.append("th,td{border:1px solid #444;padding:8px;text-align:left}");
        html.append("th{background:#333}.high{color:#ef5350}.medium{color:#ffa726}.low{color:#ffee58}.info{color:#90caf9}");
        html.append(".summary{display:flex;gap:2em;margin:1em 0}");
        html.append(".card{background:#2d2d2d;padding:1em;border-radius:8px;text-align:center;min-width:120px}");
        html.append(".card .num{font-size:2em;font-weight:bold}");
        html.append("</style></head><body>");
        html.append("<h1>Sluice Scan Report</h1>");
        html.append("<p>Generated: ").append(esc(now)).append(" | Total issues: ").append(issues.size()).append("</p>");

        html.append("<div class=\"summary\">");
        for (var sev : ScanIssue.Severity.values()) {
            int count = bySeverity.getOrDefault(sev, List.of()).size();
            String cls = switch (sev) { case HIGH -> "high"; case MEDIUM -> "medium"; case LOW -> "low"; case INFORMATION -> "info"; };
            html.append("<div class=\"card\"><div class=\"num ").append(cls).append("\">").append(count).append("</div>");
            html.append("<div>").append(sev).append("</div></div>");
        }
        html.append("</div>");

        for (var sev : ScanIssue.Severity.values()) {
            List<ScanIssue> group = bySeverity.getOrDefault(sev, List.of());
            if (group.isEmpty()) continue;
            html.append("<h2>").append(sev).append(" (").append(group.size()).append(")</h2>");
            html.append("<table><tr><th>Issue</th><th>URL</th><th>Confidence</th><th>Detail</th><th>Remediation</th></tr>");
            for (ScanIssue i : group) {
                html.append("<tr><td>").append(esc(i.name())).append("</td>");
                html.append("<td>").append(esc(i.url())).append("</td>");
                html.append("<td>").append(i.confidence()).append("</td>");
                html.append("<td>").append(esc(i.detail())).append("</td>");
                html.append("<td>").append(esc(i.remediation())).append("</td></tr>");
            }
            html.append("</table>");
        }

        html.append("</body></html>");
        Files.writeString(output, html.toString(), StandardCharsets.UTF_8);
    }

    public static void writeXml(List<ScanIssue> issues, Path output) throws IOException {
        StringBuilder xml = new StringBuilder();
        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<scanReport generator=\"Sluice\" timestamp=\"")
           .append(LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)).append("\">\n");
        xml.append("  <summary total=\"").append(issues.size()).append("\"");
        var bySev = issues.stream().collect(Collectors.groupingBy(ScanIssue::severity, Collectors.counting()));
        for (var sev : ScanIssue.Severity.values()) {
            xml.append(" ").append(sev.name().toLowerCase()).append("=\"")
               .append(bySev.getOrDefault(sev, 0L)).append("\"");
        }
        xml.append("/>\n");

        for (ScanIssue i : issues) {
            xml.append("  <issue>\n");
            xml.append("    <name>").append(xmlEsc(i.name())).append("</name>\n");
            xml.append("    <severity>").append(i.severity()).append("</severity>\n");
            xml.append("    <confidence>").append(i.confidence()).append("</confidence>\n");
            xml.append("    <url>").append(xmlEsc(i.url())).append("</url>\n");
            xml.append("    <issueType>").append(xmlEsc(i.issueType())).append("</issueType>\n");
            xml.append("    <detail>").append(xmlEsc(i.detail())).append("</detail>\n");
            if (i.remediation() != null && !i.remediation().isEmpty())
                xml.append("    <remediation>").append(xmlEsc(i.remediation())).append("</remediation>\n");
            if (i.background() != null && !i.background().isEmpty())
                xml.append("    <background>").append(xmlEsc(i.background())).append("</background>\n");
            xml.append("  </issue>\n");
        }
        xml.append("</scanReport>\n");
        Files.writeString(output, xml.toString(), StandardCharsets.UTF_8);
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String xmlEsc(String s) {
        return esc(s);
    }
}

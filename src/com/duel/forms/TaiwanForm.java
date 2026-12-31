package com.duel.forms;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.*;
import javax.xml.transform.*;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.*;

/** Cell mapping for the Duel to Taiwan commercial invoice and packing list. */
final class TaiwanForm {
    static final int PRICE = 52, NET = 28, GROSS = 30;
    static final String TITLE = "Duel to Taiwan";
    private static final String NS = "http://schemas.openxmlformats.org/spreadsheetml/2006/main";
    private final Map<String, byte[]> parts = new LinkedHashMap<>();
    private final Map<String, Element> cells = new HashMap<>();
    private final List<String> strings = new ArrayList<>();
    private final Document sheet;
    private static final String SHEET = "xl/worksheets/sheet1.xml";

    TaiwanForm(InputStream source) throws Exception {
        int total = 0;
        try (ZipInputStream zip = new ZipInputStream(source)) {
            ZipEntry entry;
            byte[] buf = new byte[8192];
            while ((entry = zip.getNextEntry()) != null) {
                if (parts.size() >= 1024 || parts.containsKey(entry.getName()))
                    throw new IOException("Unexpected workbook structure.");
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                int count;
                while ((count = zip.read(buf)) != -1) {
                    total += count;
                    if (total > 16 * 1024 * 1024) throw new IOException("Workbook exceeds 16 MB unpacked.");
                    out.write(buf, 0, count);
                }
                parts.put(entry.getName(), out.toByteArray());
            }
        }
        if (parts.containsKey("xl/sharedStrings.xml")) {
            NodeList list = parse("xl/sharedStrings.xml").getElementsByTagNameNS(NS, "si");
            for (int i = 0; i < list.getLength(); i++) strings.add(content((Element)list.item(i), "t"));
        }
        sheet = parse(SHEET);
        NodeList list = sheet.getElementsByTagNameNS(NS, "c");
        for (int i = 0; i < list.getLength(); i++) {
            Element cell = (Element)list.item(i);
            cells.put(cell.getAttribute("r"), cell);
        }
        String[][] labels = {{"A1","COMMERCIAL INVOICE & PACKING LIST"},{"B15","Notify party"},
            {"E24","14. Quantity"},{"F24","15. Unit price"},{"G24","16. Amount"},
            {"E20","17. Net WT"},{"F20","18. Gross WT"}};
        for (String[] label : labels)
            if (!value(label[0]).trim().equalsIgnoreCase(label[1]))
                throw new IOException("Select the original Duel to Taiwan workbook.");
        for (String ref : new String[]{"B16","B17","B18","B19","B20","B21","E26","F26","G26","E21","F21","E35","G35"})
            if (!cells.containsKey(ref)) throw new IOException("Missing template cell " + ref);
    }

    private Document parse(String part) throws Exception {
        byte[] data = parts.get(part);
        if (data == null) throw new IOException("Missing workbook sheet or invalid XLSX.");
        // The template uses UTF-8 OOXML. Reject declarations before invoking a platform XML parser.
        String xml = new String(data, java.nio.charset.StandardCharsets.UTF_8);
        if (xml.indexOf(0) >= 0 || xml.contains("<!DOCTYPE")) throw new IOException("Unsupported XML.");
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        DocumentBuilder builder = factory.newDocumentBuilder();
        builder.setEntityResolver((id, url) -> { throw new org.xml.sax.SAXException("External entity"); });
        return builder.parse(new ByteArrayInputStream(data));
    }
    private static String content(Element cell, String tag) {
        NodeList nodes = cell.getElementsByTagNameNS(NS, tag);
        StringBuilder text = new StringBuilder();
        for (int i=0; i<nodes.getLength(); i++) text.append(nodes.item(i).getTextContent());
        return text.toString();
    }
    String value(String ref) {
        Element cell = cells.get(ref);
        if (cell == null) return "";
        if ("inlineStr".equals(cell.getAttribute("t"))) return content(cell,"t");
        String v = content(cell, "v");
        return "s".equals(cell.getAttribute("t")) ? strings.get(Integer.parseInt(v)) : v;
    }
    private Element child(Element parent, String name, String text) {
        Element e = sheet.createElementNS(NS, name);
        parent.appendChild(e);
        if (text != null) e.setTextContent(text);
        return e;
    }
    private Element clear(String ref) {
        Element c = cells.get(ref);
        while (c.hasChildNodes()) c.removeChild(c.getFirstChild());
        c.removeAttribute("t");
        return c;
    }
    private void number(String ref, long value, String formula) {
        Element c = clear(ref);
        if (formula != null) child(c, "f", formula);
        child(c,"v",Long.toString(value));
    }
    void export(OutputStream dest, String[] party, int qty) throws Exception {
        if (qty < 1 || party.length != 6 || String.join("",party).trim().isEmpty())
            throw new IllegalArgumentException("Enter a notify party and a positive whole quantity.");
        for (int i=0; i<6; i++) {
            if (party[i].length()>32767 || party[i].matches("(?s).*[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F\\uFFFE\\uFFFF].*"))
                throw new IllegalArgumentException("Notify party contains unsupported text.");
            Element c = clear("B"+(16+i));
            c.setAttribute("t","inlineStr");
            child(child(c,"is",null),"t",party[i]).setAttributeNS("http://www.w3.org/XML/1998/namespace","xml:space","preserve");
        }
        number("E26",qty,null); number("F26",PRICE,null);
        number("G26",(long)PRICE*qty,"E26*F26");
        number("E21",(long)NET*qty,"E26*"+NET); number("F21",(long)GROSS*qty,"E26*"+GROSS);
        number("E35",qty,"E26"); number("G35",(long)PRICE*qty,"SUM(G26:H33)");
        Transformer writer = TransformerFactory.newInstance().newTransformer();
        Document chain = null;
        if (parts.containsKey("xl/calcChain.xml")) {
            chain = parse("xl/calcChain.xml");
            Element root = chain.getDocumentElement();
            for (String address : new String[]{"E21","F21"}) {
                NodeList entries = root.getElementsByTagNameNS(NS,"c");
                boolean listed=false;
                String sheetId="";
                for (int i=0; i<entries.getLength(); i++) {
                    Element e=(Element)entries.item(i);
                    if (e.hasAttribute("i")) sheetId=e.getAttribute("i");
                    if ("1".equals(sheetId) && address.equals(e.getAttribute("r"))) listed=true;
                }
                if (!listed) {
                    Element e=chain.createElementNS(NS,"c");
                    e.setAttribute("r",address); e.setAttribute("i","1"); root.appendChild(e);
                }
            }
        }
        try (ZipOutputStream zip = new ZipOutputStream(dest)) {
            for (Map.Entry<String, byte[]> part : parts.entrySet()) {
                zip.putNextEntry(new ZipEntry(part.getKey()));
                if (SHEET.equals(part.getKey())) writer.transform(new DOMSource(sheet), new StreamResult(zip));
                else if ("xl/calcChain.xml".equals(part.getKey())) writer.transform(new DOMSource(chain), new StreamResult(zip));
                else zip.write(part.getValue());
                zip.closeEntry();
            }
        }
    }
}

package com.duel.forms;

import java.io.*;

/** Run with a local template as argv[0] and a scratch output workbook as argv[1]. */
public final class ExportCheck {
    public static void main(String[] args) throws Exception {
        TaiwanForm form;
        try (InputStream in=new FileInputStream(args[0])) { form=new TaiwanForm(in); }
        String[] party={"Test & Co.","Address <2>","台北","office@example.invalid","","Contact"};
        try(OutputStream out=new FileOutputStream(args[1])) { form.export(out,party,3); }
        TaiwanForm result;
        try (InputStream in=new FileInputStream(args[1])) { result=new TaiwanForm(in); }
        String[][] checks={{"E26","3"},{"F26","52"},{"G26","156"},{"E21","84"},{"F21","90"},
            {"E35","3"},{"G35","156"},{"B16",party[0]},{"B17",party[1]},{"B18",party[2]},
            {"B20",""},{"B21",party[5]}};
        for(String[] cell:checks) if (!result.value(cell[0]).equals(cell[1])) throw new AssertionError(cell[0]);
        System.out.println("Export values verified.");
    }
}

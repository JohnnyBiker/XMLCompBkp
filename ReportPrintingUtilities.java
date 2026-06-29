package xmlCompare;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class ReportPrintingUtilities {
    static int logWidth = 250;
    public static final Predicate<Integer> isEven = (num) -> num % 2 == 0;
    public static String newExtraXmlMsg="Extra XMLs Added in New File which were not in Old File",
    oldExtraXmlMsg="XMLs Not Found in New File which were in Old File";

//Consumers to print formatted text in report

    public static final BiConsumer<String, String> printLine =
            (text, reportPath) ->
            FileLogReportHandler.writeReport(reportPath, text, true); //Interface between FileLogReportHandler and XmlComparator

    public static final Consumer<String> printDashedLine = (reportPath) ->
    {
        String content = "";
        for (int i = 0; i < logWidth; i++)
            content += "-";
        printLine.accept(content, reportPath);
    },printLineBreak=(reportPath)->printLine.accept("",reportPath);


    public static final QuadConsumer<String, String, String, String>
            printInCustomChars = (text, leftChar, rightChar, reportPath) -> {
        String content = " " + text + " ";
        if (content.length() < logWidth) {
            String tempContent = "";
            int remainingSpace = logWidth - content.length(), leftSpace = -1, rightSpace = -1;
            if (isEven.test(remainingSpace))
                leftSpace = rightSpace = remainingSpace / 2;

            else {
                leftSpace = remainingSpace / 2;
                rightSpace = leftSpace + 1;
            }
            for (int i = 0; i < leftSpace; i++)
                tempContent += leftChar;
            tempContent += content;
            for (int i = 0; i < rightSpace; i++)
                tempContent += rightChar;
            content = tempContent;
        }
        printLine.accept(content, reportPath);
    };
    public static final TriConsumer<String, String, String> printInSpecialChars = (text, specialChar, reportPath) ->
            printInCustomChars.accept(text, specialChar, specialChar, reportPath);

    public static final BiConsumer<String, String> printBetweenDashedLine = (text, reportPath) ->
    {
        printDashedLine.accept(reportPath);
        printLine.accept(text, reportPath);
        printDashedLine.accept(reportPath);
    },
          printInCenter = (text, reportPath) ->printInSpecialChars.accept(text, " ", reportPath);



    public static final QuadConsumer<String ,String, String, String> printPassReportHeading = (fileName ,f1, f2, reportPath) ->
    {
        printInCustomChars.accept(fileName+" Old XML vs New XML Comparison Pass Report","<",">", reportPath);
        printLineBreak.accept(reportPath);
        printBetweenDashedLine.accept("Old XML File at -> " + f1 + "\nNew XML File at -> " + f2, reportPath);
    },
            printFailureReportHeading = (fileName ,f1, f2, reportPath) ->
    {
        printInCustomChars.accept(fileName+" Old XML vs New XML Comparison Failure Report","<",">", reportPath);
        printLineBreak.accept(reportPath);
        printBetweenDashedLine.accept("Old XML File at -> " + f1 + "\nNew XML File at -> " + f2, reportPath);
    },
            printSummaryHeading= (fileName,f1, f2, reportPath) ->
            {
                printInCustomChars.accept(fileName+" Old XML vs New XML Comparison Summary report","<",">", reportPath);
                printLineBreak.accept(reportPath);
                printBetweenDashedLine.accept("Old XML File at -> " + f1 + "\nNew XML File at -> " + f2, reportPath);
            };

    public static final TriConsumer<Map<String,ConcurrentSkipListSet<String>>, String ,String> printTotalFailureSummary =
            (failureOccuranceMap, fileName,reportPath) ->
    {
        printDashedLine.accept(reportPath);

        int failCount = failureOccuranceMap.values().stream().mapToInt(ConcurrentSkipListSet::size).sum();
        //failureOccuranceMap.values().stream().mapToInt(Integer::intValue).sum();
        printInCenter.accept("XML Comparison Failure/Error Occurrences", reportPath);
        for(Map.Entry<String,ConcurrentSkipListSet<String>> entry:failureOccuranceMap.entrySet())
                 printLine.accept("~"+fileName+" : "+
                         entry.getKey()+" | "+
                         entry.getValue().size()+
                         " | UniqueIds->"+entry.getValue(),reportPath);


        printLine.accept("Total Issues Found : "+failCount, reportPath);
    };
    public static final BiConsumer<Map<String,ConcurrentSkipListSet<String>>, String> printFailureSummary = (failureOccuranceMap, reportPath) ->
    {
        printDashedLine.accept(reportPath);

        int failCount = failureOccuranceMap.values().stream().mapToInt(ConcurrentSkipListSet::size).sum();
                //failureOccuranceMap.values().stream().mapToInt(Integer::intValue).sum();
        printInCenter.accept("XML Comparison Failure/Error Occurrences", reportPath);
        for(Map.Entry<String,ConcurrentSkipListSet<String>> entry:failureOccuranceMap.entrySet())
                printLine.accept(entry.getKey()+" | "+
                        entry.getValue().size()+
                        " | UniqueIds->"+entry.getValue(),reportPath);

        printLine.accept("Total Issues Found : "+failCount, reportPath);
    };

    public static final BiConsumer<Integer,String> printPassCount = (passCount, reportPath) ->
     printBetweenDashedLine.accept("Total XMLs matched : " + passCount, reportPath),
            printFailCount = (failCount, reportPath) ->
                    printBetweenDashedLine.accept("Total XMLs mismatched : " + failCount, reportPath);

    public static final Consumer<String> printReportFooter = (reportPath) ->
    {
        printDashedLine.accept(reportPath);
        printLineBreak.accept(reportPath);
        printInCustomChars.accept("End Of Report","<",">",reportPath);
        printLineBreak.accept(reportPath);
        printDashedLine.accept(reportPath);
    };


//Methods to return formatted text
    public static String getTextInCustomChars (String text,String leftChar,String rightChar)
    {
        String content = " " + text + " ";
        if (content.length() < logWidth) {
            String tempContent = "";
            int remainingSpace = logWidth - content.length(), leftSpace = -1, rightSpace = -1;
            if (isEven.test(remainingSpace))
                leftSpace = rightSpace = remainingSpace / 2;

            else {
                leftSpace = remainingSpace / 2;
                rightSpace = leftSpace + 1;
            }
            for (int i = 0; i < leftSpace; i++)
                tempContent += leftChar;
            tempContent += content;
            for (int i = 0; i < rightSpace; i++)
                tempContent += rightChar;
            content = tempContent;
        }
        return content;
    }

    public static String  getInAstriskBetweenDashedLines (String text)

    {
       String line= getDashedLine();
       return line+"\n"+
               getTextInCustomChars(text, "*","*")+
               "\n"+line;

    }
    public static String getDashedLine ()
    {
        String content = "";
        for (int i = 0; i < logWidth; i++)
            content += "-";
        return content;
    }

    public static String getInCenter(String text)
    {
        return getTextInCustomChars(text," "," ");
    }


    public static String  getCompareHeading(String uniqueTag,
                                            String oldXmlBody,String newXmlBody)
    {
        return
                getInAstriskBetweenDashedLines("XML Comparison Report")+"\n"+
                        getInCenter("| Unique Tags found : "+uniqueTag)+"\n\n"+
                        "Old XML Body : "+oldXmlBody+"\n\nNew XML Body : "+newXmlBody+"\n";
    }
    public static String  getCompareHeadingForMissMatchKey(String uniqueTag1,String uniqueTag2,
                                            String oldXmlBody,String newXmlBody)
    {
        return
                getInAstriskBetweenDashedLines("XML Comparison Report (Unique Tags Didn't Matched)")+"\n"+
                        getInCenter("| Unique Tags for old xml : "+uniqueTag1)+"\n"+
                        "Old XML Body : "+oldXmlBody+"\n\n"+
                        getInCenter("| Unique Tags for new xml : "+uniqueTag2)+
                        "\nNew XML Body : "+newXmlBody+"\n";
    }
    public static String getBetweenDashedLine(String text)
    {
        return "\n"+getDashedLine()+"\n"
                    +text+"\n"+
                getDashedLine();
    }

    public static void buildFullSummary(Map<String, Map<String, ConcurrentSkipListSet<String>>> totalSummaryMap,
                                        String reportPath) {
        printDashedLine.accept(reportPath);
        printInCenter.accept("XML Comparison Consolidated Failure Summary Report", reportPath);
        printDashedLine.accept(reportPath);
        printLineBreak.accept(reportPath);
       String reportHeader = "XMLs having mismatch -> ";
        for (Map.Entry<String, Map<String, ConcurrentSkipListSet<String>>> entry : totalSummaryMap.entrySet())
        {
            String fileName = entry.getKey();
            reportHeader+=(fileName+" | ");
        }
        printLine.accept(reportHeader, reportPath);
        printDashedLine.accept(reportPath);
        printInCenter.accept("Consolidated Failure Summary", reportPath);
        printDashedLine.accept(reportPath);

        for (Map.Entry<String, Map<String, ConcurrentSkipListSet<String>>> entry : totalSummaryMap.entrySet()) {
            String fileName = entry.getKey();
            Map<String, ConcurrentSkipListSet<String>> summaryMap = entry.getValue();
            printInCenter.accept("File : "+fileName, reportPath);
            printTotalFailureSummary.accept(summaryMap,fileName, reportPath);
            printLineBreak.accept(reportPath);
            printDashedLine.accept(reportPath);
        }

    }




}

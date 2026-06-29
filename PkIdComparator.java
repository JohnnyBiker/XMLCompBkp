package xmlCompare;

import java.util.*;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.stream.Collectors;

import static xmlCompare.FileLogReportHandler.getFirstLine;
import static xmlCompare.ReportPrintingUtilities.*;

public class PkIdComparator {
    String failureReportPath="_FailureReport.text",
            successReportPath="_SuccessReport.text",
            summaryPath="_SummaryReport.text";
    public Map<String, ConcurrentSkipListSet<String>> compare(String filePath1,
                                                              String filePath2,
                                                              String fileName,
                                                              String reportDirPath)
    {

        failureReportPath=reportDirPath+fileName+failureReportPath;
        successReportPath=reportDirPath+fileName+successReportPath;
        summaryPath=reportDirPath+fileName+summaryPath;

        String xml1=getFirstLine(filePath1),xml2=getFirstLine(filePath2),
                    pkId1,pkId2,
                pkIdNotFoundMsg1="ConsumerSyncLog PK Ids Not Found in New XML",
                pkIdNotFoundMsg2="ConsumerSyncLog Pk Ids Found Extra in New XML";
        List<String> pkIdList1=new ArrayList<>()
                    ,pkIdList2=new ArrayList<>();
        Map<String, ConcurrentSkipListSet<String>> failureSumaryMap=
                new HashMap<>();
        ConcurrentSkipListSet<String>
                pkIdNf1=new ConcurrentSkipListSet<>(),
                pkIdNf2=new ConcurrentSkipListSet<>();

        if(xml1==null)
        {
            System.out.println("Error reading files: "+filePath1);
            return null;
        }
        if(xml2==null)
        {
            System.out.println("Error reading files: "+filePath2);
            return null;
        }
        pkId1=xml1.split("<XConsumerSyncLogpkId>")[1].split("</XConsumerSyncLogpkId>")[0];
        pkId2=xml2.split("<XConsumerSyncLogpkId>")[1].split("</XConsumerSyncLogpkId>")[0];



        pkIdList1 = Arrays.stream(pkId1.split("\\|"))
                            .map(x->"PK ID = "+x.trim())
                          .collect(Collectors.toList());

        pkIdList2 = Arrays.stream(pkId2.split("\\|"))
                          .map(x->"PK ID = "+x.trim())
                          .collect(Collectors.toList());
        System.out.println("PK Ids in Old XML: "+pkIdList1);
        System.out.println("PK Ids in New XML: "+pkIdList2);
        System.out.println("PK Ids size in Old XML: "+pkIdList1.size());
        System.out.println("PK Ids size in New XML: "+pkIdList2.size());

        for(String pkId:pkIdList1)
            if(!pkIdList2.contains(pkId))
               pkIdNf1.add(pkId);
        for(String pkId:pkIdList2)
            if(!pkIdList1.contains(pkId))
                pkIdNf2.add(pkId);

        if(!pkIdNf1.isEmpty())
            failureSumaryMap.put(pkIdNotFoundMsg1, pkIdNf1);
        if(!pkIdNf2.isEmpty())
            failureSumaryMap.put(pkIdNotFoundMsg2, pkIdNf2);


        if(!failureSumaryMap.isEmpty())
        {
            printFailureReportHeading.
                    accept(fileName,filePath1,filePath2,failureReportPath);
            printSummaryHeading.accept(fileName,filePath1,filePath2,summaryPath);

            failureSumaryMap.
                    forEach((key,val)->{
                        printLine.accept(key+"->"+val,failureReportPath);
                    });
            printFailureSummary.accept(failureSumaryMap,summaryPath);
        }

        return failureSumaryMap;
    }
}

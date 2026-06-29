package xmlCompare;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.function.BiPredicate;
import java.util.function.Predicate;

import static xmlCompare.FileLogReportHandler.*;
import static xmlCompare.FileLogReportHandler.moveFile;
import static xmlCompare.ReportPrintingUtilities.buildFullSummary;

public class XMLCompareRunner {



    private static final BiPredicate<List<String>,List<String>> isFileEligibleForCompare=(oldFileNames,newFileNames)->
    {
        for (String oldFile: oldFileNames)
            for (String newFile : newFileNames)
                if ((getRelevantFileName(oldFile).equalsIgnoreCase(getRelevantFileName(newFile)))||
                    (oldFile.toLowerCase().contains("multiaddresses") && newFile.toLowerCase().contains("maintainorg")))
                    return true;
        return false;
    };

    private static BiPredicate<List<String>,String> containsFileByPartialName=(flist,fnamePart)->{
        for(String file:flist)
            if(getRelevantFileName(file).toLowerCase().contains(fnamePart.toLowerCase()))
                return true;
        return false;
    };



    private static final Predicate<String> isEnabled= x->x.equalsIgnoreCase("yes") ||
                                                    x.equalsIgnoreCase("y");

    public static void setPermissonToAll(String fileName,String permOct) throws Exception {
       ProcessBuilder pb = new ProcessBuilder("/bin/chmod", "-R", permOct, fileName);
        Process process = pb.start();
        int exitCode = process.waitFor();
        if (exitCode == 0) {
            System.out.println("Permissions changed successfully.\nfile:"+ fileName +
                    "\nPermissions set to : "+permOct);
        } else {
            System.out.println("Failed to change permissions.");
        }
    }





    public static void main(String[] args) {
        String propPath=
                System.getProperty("user.dir")+
                        File.separator+ "resource"+
                        File.separator+ "XML_Comparator_Properties.properties";
        Map<String,Map<String, ConcurrentSkipListSet<String>>> totalSummaryMap=new TreeMap<>();
        boolean moveFilesToReportDir;
        try {
            FileInputStream inputStream = new FileInputStream(propPath);
            Properties prop = new Properties();
            prop.load(inputStream);
            String perm=prop.getProperty("ReportPermissions"),
            delta=prop.getProperty("Delta"),
            machEnv=prop.getProperty("MachEnv");
            moveFilesToReportDir = isEnabled.test(prop.getProperty("MoveFilesToReportDir").trim());

            String oldInpDir=System.getProperty("user.dir") + File.separator+ "input"+ File.separator+ "oldXmls", //Directory containing new xmls
                    newInpDir=System.getProperty("user.dir") + File.separator+ "input"+ File.separator+ "newXmls", //Directory containing old xmls
                    reportDir=System.getProperty("user.dir") + File.separator+ "output"+File.separator; //Directory to store reports


            //clearDirectory(reportDir); //Clearing the report directory
            String reportDirName="XML_Comparison_Report_"+getFileTimestamp();
            if(delta!=null && !delta.trim().isEmpty() && !delta.equalsIgnoreCase("na"))
                reportDirName+="_"+delta+"_Delta";
            reportDir=reportDir+reportDirName;
            String rootReportDir=reportDir; //Storing the root report directory for later use

            reportDir+=File.separator;
            oldInpDir+=File.separator;
            newInpDir+=File.separator;

            List<String> oldFileNames = getAllFileNames(oldInpDir),
                    newFileNames = getAllFileNames(newInpDir);
            if (oldFileNames.isEmpty() || newFileNames.isEmpty())
            {
                System.out.println("No files found in old or new input directories. Exiting...");
                return;
            }
            if(!isFileEligibleForCompare.test(oldFileNames,newFileNames))
            {
                 System.out.println("No files found eligible for compare in input directories. Exiting...");
                  return;
            }
//            if(containsFileByPartialName.test(oldFileNames,"maintainorg") &&
//                    containsFileByPartialName.test(oldFileNames,"multiaddress"))
//                for(String oldFile: oldFileNames)
//                    if(oldFile.toLowerCase().contains("multiaddress"))
//                        XmlComparator.collectXmaids(oldInpDir + oldFile);



            createFolder(reportDir);
            System.out.println("old inp dir : "+oldInpDir);
            System.out.println("new inp dir : "+newInpDir);
            System.out.println("report dir : "+reportDir);
            System.out.println("old files found : "+oldFileNames.size());
            System.out.println("new files found : "+newFileNames.size());
            System.out.println("\nSearch initiated for file's eligible for comparison...\n");
            for (String oldFile: oldFileNames) {

                for (String newFile : newFileNames)
                {
                    if(oldFile.toLowerCase().contains("multiaddresses")
                            && newFile.toLowerCase().contains("maintainorg"))
                    {
                        System.out.println("Eligible Files Found :\nOld file name : "+oldFile+
                                "\nNew file name : "+newFile);
                        String reportDirectory=reportDir+getRelevantFileName(newFile);
                        createFolder(reportDirectory);


                        System.out.println("Parallel run started at "+getTimestamp());
                        Map<String, ConcurrentSkipListSet<String>> sumaryMap;

                        XmlComparator xComp = new XmlComparator();
                        sumaryMap = xComp.compareMO(oldInpDir + oldFile,
                                newInpDir + newFile,
                                getRelevantFileName(newFile),
                                reportDirectory + File.separator,
                                propPath);

                        System.out.println("Comparison ended at "+getTimestamp());

                        if(sumaryMap!=null && !sumaryMap.isEmpty())
                            totalSummaryMap.put(getRelevantFileName(newFile), sumaryMap);


                 }

                if (getRelevantFileName(oldFile).equalsIgnoreCase(getRelevantFileName(newFile))
                            && !getRelevantFileName(newFile).toLowerCase().contains("maintainorg"))
                    {
                        System.out.println("Eligible Files Found :\nOld file name : "+oldFile+
                                "\nNew file name : "+newFile);
                        String reportDirectory=reportDir+getRelevantFileName(oldFile);
                        createFolder(reportDirectory);


                        System.out.println("Parallel run started at "+getTimestamp());
                        Map<String, ConcurrentSkipListSet<String>> sumaryMap;
                        if(getRelevantFileName(oldFile).toLowerCase()
                                .contains("uniquepk")){
                            PkIdComparator pkIdComp=new PkIdComparator();
                            sumaryMap= pkIdComp.compare(oldInpDir + oldFile,
                                    newInpDir + newFile,
                                    getRelevantFileName(oldFile),
                                    reportDirectory + File.separator);
                        }
                        else
                        {
                            XmlComparator xComp = new XmlComparator();
                            sumaryMap = xComp.compare(oldInpDir + oldFile,
                                    newInpDir + newFile,
                                    getRelevantFileName(oldFile),
                                    reportDirectory + File.separator,
                                    propPath);
                        }
                        System.out.println("Comparison ended at "+getTimestamp());

                        if(sumaryMap!=null && !sumaryMap.isEmpty())
                            totalSummaryMap.put(getRelevantFileName(oldFile), sumaryMap);
                    }
                }

                }
            if (moveFilesToReportDir) {
                createFolder(rootReportDir + File.separator + "inputXmls");
                for (String oldFile : oldFileNames)
                {

                    String oldXmlInpReportPath = rootReportDir + File.separator + "inputXmls" + File.separator + "oldXml";
                    createFolder(oldXmlInpReportPath);
                    moveFile(oldInpDir + oldFile,
                            oldXmlInpReportPath + File.separator + oldFile);
                }
                for (String newFile : newFileNames)
                {
                    String newXmlInpReportPath = rootReportDir + File.separator + "inputXmls" + File.separator + "newXml";
                    createFolder(newXmlInpReportPath);
                    moveFile(newInpDir + newFile,
                            newXmlInpReportPath + File.separator + newFile);
                }
            }

            System.out.println("\nEnd of Tear Down Processes\n");

            String fullSummaryReportPath=rootReportDir+File.separator+"ConsolidatedSummaryReport_"+delta+".txt";
            buildFullSummary(totalSummaryMap,fullSummaryReportPath);

            if(!machEnv.toLowerCase().contains("win"))
                setPermissonToAll(rootReportDir,perm); //Setting permissions to all files in the report directory

        } catch (Exception e) {
            e.printStackTrace();
        }
        System.out.println("\nProcess completed at "+getTimestamp());
    }



}
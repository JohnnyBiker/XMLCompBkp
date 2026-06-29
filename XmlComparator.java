package xmlCompare;

import org.w3c.dom.Document;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.Map.Entry;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListSet;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.*;
import java.util.stream.Stream;

import static xmlCompare.FileLogReportHandler.*;
import static xmlCompare.ReportPrintingUtilities.*;

public class XmlComparator {

	private static Map<String, ConcurrentSkipListSet<String>> mpinTinXmaidMap =
			new ConcurrentHashMap<>();
    private boolean ignoreNewToOld,ignoreOldToNew;
	private final String xpSeperator=XmlNode.seperator;
    private final String oldXmlType="Old XML";
    private final String newXmlType="New XML";
	private final Predicate<String> tagHasContent=
			tag->!tag.equals("No Unique Tag Found") && !tag.trim().isEmpty();
	private final ConcurrentSkipListSet<String> exeptionIds=new ConcurrentSkipListSet<>();
	private  final
	TriFunction<String, String, String, XmlNode> createXmlNode = XmlNode::new; //Interface between XmlNode and XmlComparator
	private static final UnaryOperator<String> removeIndexes= xpath -> xpath.replaceAll("\\[\\d+\\]", "");
	private ArrayList<String> skipTags,fullSkipTags,occuranceSkipTags;
	private final Map<String, ConcurrentSkipListSet<String>> failureOccurance = new ConcurrentHashMap<>();

	private final List<String> oldExtraXmls = Collections.synchronizedList(new ArrayList<>());
	private final List<String> newExtraXmls = Collections.synchronizedList(new ArrayList<>());
	private final Consumer<String>
            initializeSkipTags= expTag->
			        skipTags=new ArrayList<>(Arrays.asList(expTag.split("\\|"))),
			initializeFullSkipTags=expTag->
					fullSkipTags=new ArrayList<>(Arrays.asList(expTag.split("\\|"))),
            initializeOccuranceSkipTags =expTag->
                    occuranceSkipTags=new ArrayList<>(Arrays.asList(expTag.split("\\|"))) ;



	private  String failureReportPath="_FailureReport.text",
			successReportPath="_SuccessReport.text",
			summaryPath="_SummaryReport.text",
			FileName="";
	private boolean debugMode;
	private final AtomicInteger failureCount = new AtomicInteger(0);
	private final AtomicInteger passCount = new AtomicInteger(0);
	private final Predicate<String> hasSkipParentTag = node -> {
		for(String tag:fullSkipTags)
			if(node.contains(tag))
				return true;
		return false;
	},
     hasSkipOccuranceTag = node -> {
        try {
            for (String tag : occuranceSkipTags)
                if (node.contains(tag))
                    return true;
        }catch(NullPointerException e)
        {
            System.out.println(occuranceSkipTags.size());
            e.printStackTrace();
        }
        return false;
    };
	private final BiPredicate<String,String> hasMaid= (id,maid)-> mpinTinXmaidMap.containsKey(id.trim()) &&
																	mpinTinXmaidMap.get(id.trim())!=null &&
																	!mpinTinXmaidMap.get(id.trim()).isEmpty() &&
																	mpinTinXmaidMap.get(id.trim()).contains
																			(maid.split("~")[0].trim());

	private  final Function<String,Document> createDocument=(xml)->{
		try {
			// Sanitize the XML content
			xml = sanitizeXml(xml);

			DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance(); // Create a DocumentBuilderFactory
			DocumentBuilder builder = factory.newDocumentBuilder(); // Create a DocumentBuilder

			InputSource is = new InputSource(new StringReader(xml));
			Document document = builder.parse(is); // Parse the XML file and get the document
			document.getDocumentElement().normalize(); // Normalize the XML structure
			return document;
		}catch (Throwable e){
			//e.printStackTrace();
			System.out.println("Error in creating document from xml\nExeption Found:\n"+e);
			return null;
		}
	};

	public static String sanitizeXml(String xmlContent) {
	    // Removes characters that are not valid in XML 1.0
	    return xmlContent.replaceAll("[^\\x09\\x0A\\x0D\\x20-\\uD7FF\\uE000-\\uFFFD]", "");
	}

	public static String removeTagContent(String xml, String tag) {
	    // Regex to match <tag>...</tag> (non-greedy)
	    String regex = "<" + tag + "[^>]*?>.*?</" + tag + ">";
	    return xml.replaceAll(regex, "");
	}

	public static void collectXmaids(String MaFilePath)
	{
		try {
			ForkJoinPool customThreadPool=new ForkJoinPool();
			customThreadPool.submit(() -> {
				try (Stream<String> lines = Files.lines(Paths.get(MaFilePath))) {
					lines.filter(Objects::nonNull).forEach(xml -> {
						String mpinTin,
								mpin=getTagValue(xml, "MPIN"),
								tin=getTagValue(xml, "TIN"),
						maid=getTagValue(xml, "XMAID")
								//,partyAddrObj=getPartyAddrObj(xml)
								;

						mpinTin="MPIN = "+mpin+" | "+"TIN = "+tin+" | ";
						mapKeyToList(mpinTinXmaidMap, mpinTin.trim(), maid.trim());

					});
				} catch (Exception e) {
					e.printStackTrace();
									}
			}).get(); // Wait for the task to complete
		} catch (Exception e) {
			e.printStackTrace();
		}
	}

	public static String getPartyAddrObj(String xml)
	{
		String[] partyObjs = xml.split("TCRMPartyAddressBObj>");
		for(String partyObj:partyObjs)
			if(partyObj.contains("<AddressUsageType>1000001</AddressUsageType>"))
				return partyObj;
		return "";
	}

	public static String getTagValue(String xml, String tag) {
		String startTag="",endTag="";
		if(tag.equalsIgnoreCase("LTK") || tag.equalsIgnoreCase("Life Time Key"))
		{
			startTag="<msg:providerIDObj><msg:enterpriseID><value>";
			endTag="</value></msg:enterpriseID></msg:providerIDObj>";
		}
		else if (tag.equalsIgnoreCase("XMAID")) {

			String[] partyObjs = xml.split("TCRMPartyAddressBObj>");
			for(String partyObj:partyObjs)
			{
				if(partyObj.contains("<AddressUsageType>1000001</AddressUsageType>")
				&& partyObj.contains("<XMAID>"))
				{
					String xmaid= partyObj.substring(
							partyObj.indexOf("<XMAID>") + "<XMAID>".length(),
							partyObj.indexOf("</XMAID>"));
					return xmaid.split("~")[0];
				}
			}
		}
		else if (tag.equalsIgnoreCase("ObjMAID")) {

			String[] partyObjs = xml.split("TCRMPartyAddressBObj>");
			for(String partyObj:partyObjs)
			{
				if(partyObj.contains("<AddressUsageType>1000000</AddressUsageType>")
						&& partyObj.contains("<ObjectReferenceId>")
						&& partyObj.contains("1000000</ObjectReferenceId>"))
				{
					return partyObj.split("<ObjectReferenceId>")[1].split("1000000</ObjectReferenceId>")[0];
				}
			}
		}
		else if(tag.equalsIgnoreCase("MPIN"))
		{
			String[] adminPartyObjs = xml.split("<TCRMAdminContEquivBObj>");
			for(String partyObj:adminPartyObjs)
			{
				if(partyObj.contains("</TCRMAdminContEquivBObj>")
					&& partyObj.split("</TCRMAdminContEquivBObj>")[0].contains("<AdminSystemType>1000000</AdminSystemType>")
						&& partyObj.split("</TCRMAdminContEquivBObj>")[0].contains("<AdminPartyId>")
						)
				{
					return getTagValue(partyObj.split("</TCRMAdminContEquivBObj>")[0],
							"adminPartyId");
				}
			}
		}
		else if(tag.equalsIgnoreCase("HCP MPIN"))
		{
			if(xml.contains("TCRMPartyRelationshipBObj")) {
				xml = removeTagContent(xml, "TCRMPartyRelationshipBObj");
				//System.out.println("\nxml after removing partyrel\n"+xml);
			}
			return getTagValue(xml,"MPIN");
		}
		else if(tag.equalsIgnoreCase("HCO MPIN HCPR"))
		{
			String[] adminPartyObjs = xml.split("TCRMOrganizationBObj>")[1]
					.split("<TCRMAdminContEquivBObj>");
			for(String partyObj:adminPartyObjs)
			{
				if(
						partyObj.contains("</TCRMAdminContEquivBObj>")
						&&	(partyObj.split("</TCRMAdminContEquivBObj>")[0].contains("<ObjectReferenceId>1</ObjectReferenceId>")
								||partyObj.split("</TCRMAdminContEquivBObj>")[0].contains("<ObjectReferenceId>2</ObjectReferenceId>")
						)
						&& partyObj.split("</TCRMAdminContEquivBObj>")[0].contains("<AdminSystemType>1000000</AdminSystemType>")
						&& partyObj.contains("<AdminPartyId>")
				)
				{
					return getTagValue(partyObj.split("</TCRMAdminContEquivBObj>")[0], "adminPartyId");
				}
			}
		}
		else if(tag.equalsIgnoreCase("HCP MPIN HCPR"))
		{
			String[] adminPartyObjs = xml.split("TCRMPersonBObj>")[1]
					.split("<TCRMAdminContEquivBObj>");
//			System.out.println("Admin Party Objs "+adminPartyObjs.length);
			for(String partyObj:adminPartyObjs)
			{
				if(
						partyObj.contains("</TCRMAdminContEquivBObj>") &&
						partyObj.split("</TCRMAdminContEquivBObj>")[0].contains("<AdminSystemType>1000000</AdminSystemType>")
						&& partyObj.split("</TCRMAdminContEquivBObj>")[0].contains("<AdminPartyId>")
						)
				{
					return getTagValue(partyObj.split("</TCRMAdminContEquivBObj>")[0], "adminPartyId");
				}
			}
		}
		else if(tag.equalsIgnoreCase("HCO TIN"))
		{
			String[] adminPartyObjs = xml.split("TCRMOrganizationBObj>")[1]
					.split("<TCRMPartyIdentificationBObj>");
			for(String partyObj:adminPartyObjs)
			{

				if(
						partyObj.contains("</TCRMPartyIdentificationBObj>")
								&&	partyObj.split("</TCRMPartyIdentificationBObj>")[0].contains("<ObjectReferenceId>1</ObjectReferenceId>")
								&& (
								partyObj.split("</TCRMPartyIdentificationBObj>")[0].contains("<IdentificationType>1000009</IdentificationType><IdentificationNumber>") ||
								partyObj.split("</TCRMPartyIdentificationBObj>")[0].contains("<IdentificationType>1000010</IdentificationType><IdentificationNumber>") ||
								partyObj.split("</TCRMPartyIdentificationBObj>")[0].contains("<IdentificationType>1</IdentificationType><IdentificationNumber>") ||
								partyObj.split("</TCRMPartyIdentificationBObj>")[0].contains("<IdentificationType>6</IdentificationType><IdentificationNumber>")
						)
								&& partyObj.split("</TCRMPartyIdentificationBObj>")[0].contains("<IdentificationNumber>")
				)

				{
					//System.out.println( "passed : "+partyObj.split("</TCRMPartyIdentificationBObj>")[0]);
					return getTagValue(partyObj.split("</TCRMAdminContEquivBObj>")[0], "TaxId");
				}
			}
		}
		else if(tag.equalsIgnoreCase("TIN"))
		{
			String[] adminPartyObjs = xml.split("<TCRMPartyIdentificationBObj>");
			for(String partyObj:adminPartyObjs)
			{
				if(partyObj.contains("</TCRMPartyIdentificationBObj>")
				&& (partyObj.split("</TCRMPartyIdentificationBObj>")[0].contains("<IdentificationType>1000009</IdentificationType>") ||
						partyObj.split("</TCRMPartyIdentificationBObj>")[0].contains("<IdentificationType>1000010</IdentificationType>") ||
						partyObj.split("</TCRMPartyIdentificationBObj>")[0].contains("<IdentificationType>1</IdentificationType>") ||
						partyObj.split("</TCRMPartyIdentificationBObj>")[0].contains("<IdentificationType>6</IdentificationType>") )
						&& partyObj.contains("<IdentificationNumber>")
						)
				{
					return getTagValue(partyObj.split("</TCRMPartyIdentificationBObj>")[0], "TaxId");
				}
			}
		}
		else if(tag.equalsIgnoreCase("adminPartyId"))
		{
			if(xml.contains("</AdminPartyId><AdminSystemType>1000000</AdminSystemType>"))
			{
				startTag="<AdminPartyId>";
				endTag="</AdminPartyId><AdminSystemType>1000000</AdminSystemType>";
			}
			else if(xml.contains("<AdminSystemType>1000000</AdminSystemType><AdminPartyId>"))
			{
				startTag="<AdminSystemType>1000000</AdminSystemType><AdminPartyId>";
				endTag="</AdminPartyId>";
			}
		}

		else if(tag.equalsIgnoreCase("TaxId"))//1000009,1000010,1,6
		{
			if(xml.contains("</IdentificationType><IdentificationNumber>"))
			{
				if(xml.contains("<IdentificationType>1000009</IdentificationType><IdentificationNumber>"))
					startTag="<IdentificationType>1000009</IdentificationType><IdentificationNumber>";
				else if(xml.contains("<IdentificationType>1000010</IdentificationType><IdentificationNumber>"))
					startTag="<IdentificationType>1000010</IdentificationType><IdentificationNumber>";
				else if(xml.contains("<IdentificationType>1</IdentificationType><IdentificationNumber>"))
					startTag="<IdentificationType>1</IdentificationType><IdentificationNumber>";
				else if(xml.contains("<IdentificationType>6</IdentificationType><IdentificationNumber>"))
					startTag="<IdentificationType>6</IdentificationType><IdentificationNumber>";

				endTag="</IdentificationNumber>";
			}
			else if(xml.contains("</IdentificationNumber><IdentificationType>"))
			{
				startTag="<IdentificationNumber>";
				if(xml.contains("</IdentificationNumber><IdentificationType>1000009</IdentificationType>"))
					endTag="</IdentificationNumber><IdentificationType>1000009</IdentificationType>";
				else if(xml.contains("</IdentificationNumber><IdentificationType>1000010</IdentificationType>"))
					endTag="</IdentificationNumber><IdentificationType>1000010</IdentificationType>";
				else if(xml.contains("</IdentificationNumber><IdentificationType>1</IdentificationType>"))
					endTag="</IdentificationNumber><IdentificationType>1</IdentificationType>";
				else if(xml.contains("</IdentificationNumber><IdentificationType>6</IdentificationType>"))
					endTag="</IdentificationNumber><IdentificationType>6</IdentificationType>";

			}
		}

		else {
			startTag = "<" + tag + ">";
			endTag = "</" + tag + ">";
		}
		int startIndex = xml.indexOf(startTag);
		int endIndex = xml.indexOf(endTag,startIndex);
		if (xml.substring(startIndex, endIndex).contains(startTag)) {
		    startIndex = xml.lastIndexOf(startTag, endIndex);
		}

		try{
			if (startIndex != -1 && endIndex != -1) {
				startIndex += startTag.length();
				return xml.substring(startIndex, endIndex);
			}}
		catch(StringIndexOutOfBoundsException e)
		{
			System.out.println("Start Index "+startTag);
			System.out.println("End Index "+endTag);
			System.out.println("Tag "+tag);
			System.out.println("XML "+xml);
			//printLine.accept("Error in creating document from xml\nExeption Found:\n"+e,failureReportPath);
		}
		return "";
	}

	private String  getParentTag(String xpath)
	{
		String xp=xpath.trim();
		String xpArr[]=xp.split("/") ;
		return xpArr[xpArr.length-2];
	}

	private  String getMissMatchNode(String node,
									 LinkedHashMap<String,Integer> curXpMap,
									 LinkedHashMap<String,Integer> xpMap,
									 HashSet<String> missingNodeXps,
									 String extraOrMissing,
									 String UniqueKey)
	{
		//System.out.println(node);
		String xpath =node.split(xpSeperator)[1],xpOp,lastTag="",xpWithOutLastTag="";
		int firstNodeIndex=0,lastNodeIndex=0;
		boolean countMissInCurrentNode=false;


		for(int i=0;i<xpath.length();i++)
		{
			if(xpath.charAt(i)=='/')
			{
				firstNodeIndex=i;
				break;
			}
		}
		for(int i=xpath.length()-1;i>=0;i--)
		{
			if(xpath.charAt(i)=='/')
			{
				lastNodeIndex=i;
				break;
			}
		}
		lastTag=xpath.substring(lastNodeIndex+1);
		xpWithOutLastTag=xpath.substring(0,lastNodeIndex).trim();
		int missMatchtagEndIndex=0;
		String missMatch="UnKnown";

		if(xpMap.containsKey(xpath.trim())
				&& !curXpMap.get(xpath.trim()).equals(xpMap.get(xpath.trim())))
			countMissInCurrentNode=true;


		if(xpMap.containsKey(xpath.trim())
				&& curXpMap.get(xpath.trim()).equals(xpMap.get(xpath.trim()))) //checks value
			missMatch="Value is Not Same at Leaf Element Node <"+lastTag+"> under "+getParentTag(xpath);


		else  if(!xpMap.containsKey(xpath.trim())
				&& xpMap.containsKey(xpWithOutLastTag.trim())
				&&  curXpMap.get(xpWithOutLastTag.trim()).equals(xpMap.get(xpWithOutLastTag.trim()))
				) //checks if current node is only missing
			missMatch="Leaf Element "+extraOrMissing+",Node Missing at current level <"+lastTag+"> under "+getParentTag(xpath);

		else  if(xpMap.containsKey(xpath.trim())
				&& !curXpMap.get(xpath.trim()).equals(xpMap.get(xpath.trim()))
				&& xpMap.containsKey(xpWithOutLastTag.trim())
				&&  curXpMap.get(xpWithOutLastTag.trim()).equals(xpMap.get(xpWithOutLastTag.trim()))
		)//checks if only current node having count mismatch
			missMatch="Leaf Element "+extraOrMissing+",Node's Count is not same at current level <"+lastTag+"> under "+getParentTag(xpath);

		else //checks if mismatch in count or existence is due to missing parent node
		{


			//System.out.println(xpath.trim());
			for(int i=xpath.length()-1;i>firstNodeIndex+1;i--)
			{
				if(xpath.charAt(i)=='/' && i!=lastNodeIndex)
				{
					lastNodeIndex = i;
					int lastNodeEndIndex=xpath.length()-1;
					for(int k=i+1;k<xpath.length();k++)
					{
						if(xpath.charAt(k)=='/')
						{
							lastNodeEndIndex=k;
							break;
						}
					}
					xpWithOutLastTag = xpath.substring(0, lastNodeIndex).trim();
					//System.out.println("xpWithOutLastTag "+xpWithOutLastTag);


				if (
								(!xpMap.containsKey(xpath.trim())
								|| !xpMap.get(xpath.trim()).equals(curXpMap.get(xpath.trim())))
								&& xpMap.containsKey(xpWithOutLastTag.trim())
								&& curXpMap.get(xpWithOutLastTag.trim()).equals(xpMap.get(xpWithOutLastTag.trim()))
					)
					{
						missMatchtagEndIndex=lastNodeEndIndex;
						//isMatch=true;
						break;
					}
				}


			}
			//System.out.println("MissMatchTagEndIndex "+missMatchtagEndIndex);
			if(missMatchtagEndIndex!=0) {
				for(int i=missMatchtagEndIndex-1;i>0;i--)
				{
					if(xpath.charAt(i)=='/')
					{
						try{

							if(countMissInCurrentNode)
								missMatch="Leaf Element <"+lastTag+"> "+extraOrMissing+",Node Having Count Mismatch Due To";
							else
								missMatch="Leaf Element <"+lastTag+"> "+extraOrMissing+",Node Not Found Due To";

							missMatch+=(" Parent/Ancestor Node Missing <"+
										xpath.substring(i+1, missMatchtagEndIndex)+">");
						}
						catch(StringIndexOutOfBoundsException e)
						{
							System.out.println("MissMatchTagEndIndex "+missMatchtagEndIndex);
							System.out.println("Index "+i);
							printLine.accept("\nExeption Found:\n"+e,failureReportPath);
						}
						break;
					}
				}
			}
		}



		xpOp=missMatchtagEndIndex==0?xpath:xpath.substring(0,missMatchtagEndIndex);

		if(!missingNodeXps.contains(xpOp.trim()))
		{
			String key=missMatch.trim() + " | " +
					removeIndexes.apply(xpOp.trim());
			mapFailures(failureOccurance,key,UniqueKey);
			missingNodeXps.add(xpOp.trim());
		}

		return missMatch+"\nCheck element at xpath -> "+xpOp;
	}

	private  void compareAndReport(LinkedHashMap<String,Integer> oldMap,
								   LinkedHashMap<String,Integer> newMap,
								   LinkedHashMap<String,Integer> oldXpMap,
								   LinkedHashMap<String,Integer> newXpMap,
								   String heading,
								   String UniqueKey) //comparing old and new xmls and printing the result
	{


		boolean pass = true;
		String content = "";
		int nodesMissing = 0, oldNodeMissing = 0, newExtraNode = 0;
		HashSet<String> missingOldNodes = new HashSet<>(),
				missingNewNodes = new HashSet<>();
		if(!FileName.toLowerCase().contains("maintainorg")) {
            if(!ignoreOldToNew) {
                for (Entry<String, Integer> entry1 : oldMap.entrySet()) //Nodes in Old XML Which are Missing in New XML
                {

                    String node = entry1.getKey();
                    if (hasSkipParentTag.test(node))
                        continue;

                    if (!newMap.containsKey(node) ||
                            (newMap.get(node) != null &&
                                    newMap.get(node) < entry1.getValue())) {
                        pass = false;
                        String missMatch = getMissMatchNode(node, oldXpMap, newXpMap, missingOldNodes, "Missing", UniqueKey);
                        content += getBetweenDashedLine(
                                "Node found in old xml and missing in new xml:\n" + node +
                                        "\n\nMismatch Found -> " + missMatch);
                        nodesMissing++;
                        oldNodeMissing++;
                    }
                }
            }


            // printInAstriskBetweenDashedLines.accept( "Nodes in New XML Which are Missing in Old XML", reportPath);

            if(!ignoreNewToOld) {
                for (Entry<String, Integer> entry2 : newMap.entrySet()) //Nodes in New XML Which are Missing in Old XML
                {
                    String node = entry2.getKey();
                    if (hasSkipParentTag.test(node))
                        continue;
                    if (!oldMap.containsKey(node) ||
                            (oldMap.get(node) != null
                                    && oldMap.get(node) < entry2.getValue())
                    ) {
                        pass = false;
                        String missMatch = getMissMatchNode(node, newXpMap, oldXpMap, missingNewNodes, "Extra", UniqueKey);
                        content += getBetweenDashedLine(
                                "Node found in new xml which was not in old xml:\n" + node +
                                        "\n\nMismatch Found -> " + missMatch);
                        nodesMissing++;
                        newExtraNode++;
                    }
                }
            }

        }
		//printInAstriskBetweenDashedLines.accept("Mismatch in Node Occurrence in New XML vs Old XML", reportPath);

		/*
		for(Entry<String,Integer> entry:newMap.entrySet())
		{
			String node=entry.getKey();
			if(oldMap.containsKey(node))
			{
				int newOccurance=entry.getValue(),
						oldOccurance=oldMap.get(node);
				if(oldOccurance!=newOccurance)
				{
					pass=false;
					nodesMissing++;
					content+=getBetweenDashedLine(
							"Count mismatch found for node:\n"+node+"\nOccurrence in old file"+oldOccurance+"\nOccurrence in new file"+newOccurance);

					addInMapWithOccurence(failureOccurance,
							"count mismatch:" +
									removeIndexes.apply(node.split(xpSeperator)[1].trim()));
				}
			}
		}*/
		content=heading+content+
				getBetweenDashedLine
						("Total Elements Impacted (Missing or have different value) : "+nodesMissing+
								"\nTotal Old Elements Missing or have different value : "+oldNodeMissing+
								"\nTotal New Elements Extra or have different value   : "+newExtraNode+
								"\nNumber of Old Nodes Missing : "+missingOldNodes.size()+
								"\nNumber of New Nodes Added : "+missingNewNodes.size());

		if(pass)
		{
			// printLine.accept(heading,successReportPath);
			passCount.incrementAndGet();
		}
		else
		{
			if(content.contains(xpSeperator))
				content.replaceAll(xpSeperator,"->");
			printLine.accept(content,failureReportPath);
			failureCount.incrementAndGet();
		}
	}

    public void writeDuplicateLines(String inputFilePath,
                                           String outputFilePath)
            throws IOException {
        System.out.println("Checking for Duplicate Lines in File : "+inputFilePath);
        TreeMap<String,Integer> lineCountMap = new TreeMap<>();
        Path path = Paths.get(inputFilePath);
        try (BufferedReader reader = Files.newBufferedReader(path)) {
            String line;

            while ((line = reader.readLine()) != null) {
                if(!lineCountMap.containsKey(line))
                    lineCountMap.put(line,1);
                else
                    lineCountMap.put(line,lineCountMap.get(line)+1);
            }
            System.out.println("Completed Checking for Duplicate Lines in File : "+inputFilePath);
        }

        lineCountMap.forEach((line,count)->
        {
            if(count>1) {
                printLine.accept("XML : " + line,
                        outputFilePath);
                printLine.accept("Occurrences : " + count,
                        outputFilePath);
                printLine.accept(" Unique Ids : " + fetchUniqueKey(line),
                        outputFilePath);
            }
        });


    }

	public Map<String, ConcurrentSkipListSet<String>> compareMO(String filePathMA,
															  String filePathMO,
															  String fileName,
															  String reportDirPath,
															  String propPath
	)
	{
		failureReportPath=reportDirPath+fileName+failureReportPath;
		successReportPath=reportDirPath+fileName+successReportPath;
		summaryPath=reportDirPath+fileName+summaryPath;
        String DuplicateReportPath=reportDirPath+fileName+"_DuplicateXMLsReport";


        FileName=fileName;
        System.out.println(FileName);

        try {
            writeDuplicateLines(filePathMO,DuplicateReportPath+"_Old.txt");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

		String skipTags="",fullSkipTag,occSkipTag;
		AtomicReference<String> maxListUniqueTag= new AtomicReference<>("");
		int ThreadCount=2;

		AtomicInteger line2= new AtomicInteger(),
				line1= new AtomicInteger(),
				maxListSize= new AtomicInteger();
		Properties xmlProp = new Properties();
		try {
			FileInputStream inputStream = new FileInputStream(propPath);
			xmlProp.load(inputStream);
			skipTags=xmlProp.getProperty("ValueSkipTags");
			fullSkipTag=xmlProp.getProperty("FullSkipTags");
            occSkipTag=xmlProp.getProperty("OccuranceSkipTags");
			if(fileName.toLowerCase().contains("maintainorg"))
				fullSkipTag+=("|"+xmlProp.getProperty("MOFullSkipTags"));
			debugMode=xmlProp.getProperty("DebugMode").equalsIgnoreCase("yes");
			try {
				ThreadCount = Integer.parseInt(xmlProp.getProperty("ThreadCount"));
				if(ThreadCount<2)
					throw new NumberFormatException("Not a Valid Thread Count");
			}
			catch (NumberFormatException e) {
				ThreadCount=2;
			}
			initializeSkipTags.accept(skipTags);
			initializeFullSkipTags.accept(fullSkipTag);
            System.out.println("occ skip tag-"+occSkipTag+"-");
            initializeOccuranceSkipTags.accept(occSkipTag);
            System.out.println("Size of Occurance skip tag:"+occuranceSkipTags.size());
		}


		catch (Exception e)
		{
			e.printStackTrace();
			printLine.accept("\nExeption Found:\n"+e,failureReportPath);
		}
		Map<String, List<String>> xmlKeyMap = new ConcurrentHashMap<>();
		ForkJoinPool customThreadPool = new ForkJoinPool(ThreadCount); // Adjust the parallelism level as needed


		printFailureReportHeading.accept(fileName,filePathMA,filePathMO,failureReportPath);//printing heading in  failure report
		printPassReportHeading.accept(fileName,filePathMA,filePathMO,successReportPath);//printing heading in  success report
		printSummaryHeading.accept(fileName,filePathMA,filePathMO,summaryPath);//printing heading in  success report


		try {
			customThreadPool.submit(() -> {
				try (Stream<String> lines = Files.lines(Paths.get(filePathMA))) {
					lines.parallel().filter(Objects::nonNull).forEach(xml2 -> {
						//if(xml2!=null) {
						line2.getAndIncrement();
						if (debugMode)
							System.out.println(line2.get());
						String UniqueKey = fetchUniqueKey(xml2);
						synchronized (xmlKeyMap.computeIfAbsent(UniqueKey, k -> new ArrayList<>())) {
							xmlKeyMap.get(UniqueKey).add(xml2);
							if(xmlKeyMap.get(UniqueKey).size() > maxListSize.get())
							{
								maxListSize.set(xmlKeyMap.get(UniqueKey).size());
								maxListUniqueTag.set(UniqueKey);
							}
						}
						//}
					});
				} catch (Exception e) {
					e.printStackTrace();
					printLine.accept("\nException Found while reading from xml 2 #\n",failureReportPath);
					StackTraceElement[] st = e.getStackTrace();
					for(StackTraceElement s:st)
						printLine.accept(s.toString(),failureReportPath);

				}
			}).get(); // Wait for the task to complete
		} catch (Exception e) {
			e.printStackTrace();
			printLine.accept("\nException Found while reading from xml 2 \n",failureReportPath);
			StackTraceElement[] st = e.getStackTrace();
			for(StackTraceElement s:st)
				printLine.accept(s.toString(),failureReportPath);
		}
		System.out.println("keys mapped for new xmls\nNew XMLS Found : "+line2.get());
		System.out.println("Largest List Size Received : "+maxListSize.get()+
				" for Unique Key : "+maxListUniqueTag.get());
		printLine.accept("Execution Mode : Parallel\nNumber of Threads Used : "+ThreadCount,summaryPath);
		printLine.accept("Comparison started at : "+getTimestamp(),summaryPath);


		try {
			customThreadPool.submit(() -> {
				try (  Stream<String> lines = Files.lines(Paths.get(filePathMO)) )
				{

					lines.parallel().filter(Objects::nonNull).forEach(xml1 -> {
//if(xml1!=null) {
						line1.getAndIncrement();

						LinkedHashMap<String, Integer> map1 = new LinkedHashMap<>(); // old xml
						LinkedHashMap<String, Integer> map2 = new LinkedHashMap<>(); // new xml
						LinkedHashMap<String, Integer> xpSet1 = new LinkedHashMap<>();
						LinkedHashMap<String, Integer> xpSet2 = new LinkedHashMap<>();
						List<String> xml2List;

						Document document1 = createDocument.apply(xml1);
						if (document1 ==null)
						{
							handleDocCreationException(xml1,oldXmlType);
							return;
						}// Skip if document creation failed

						String UniqueKey = fetchUniqueKey(xml1), xml2 = "";
						if(xmlKeyMap.containsKey(UniqueKey)) {
							xml2List = xmlKeyMap.get(UniqueKey);
							if (UniqueKey.contains("=  |"))
								System.out.println("~"+fileName+" Missing Id XML : " + line1 + " | " + UniqueKey );
							if (debugMode) {
								int xmlLength = xml1.length();
								String xmlCategory;
								if (xmlLength > 100000 &&
										xmlLength <= 1000000)
									xmlCategory = "Average";
								else if (xmlLength > 1000000 &&
										xmlLength <= 10000000)
									xmlCategory = "Big";
								else if (xmlLength > 10000000 &&
										xmlLength <= 100000000)
									xmlCategory = "Huge";
								else if (xmlLength > 100000000)
									xmlCategory = "Very Huge";

								else
									xmlCategory = "Small";


								System.out.println("Processing XML : " + line1 + " | " + UniqueKey + " | xml size type " + xmlCategory + " | xml length " + xml1.length()
										+ " | list size  " + xml2List.size());
							}
							if (xml2List != null && !xml2List.isEmpty()) {
								Document document2;
								traverseAndAddValues(document1.getDocumentElement(), map1, xpSet1,UniqueKey);

								synchronized (xml2List) {
									if (xml2List.size() == 1) {
										xml2 = xml2List.get(0);
										document2 = createDocument.apply(xml2);
										if(document2==null)
										{
											handleDocCreationException(xml2,newXmlType);
											xml2List.remove(xml2);
											return;
										}

										traverseAndAddValues(document2.getDocumentElement(), map2, xpSet2,UniqueKey);

										xml2List.remove(xml2);
									} else
									{
										xml2 = getMostMatchedXml(xml1, map1, xml2List, map2, xpSet2);
										if(xml2.trim().isEmpty())
											return;
									}


								} //sync end

								String heading = getCompareHeading(UniqueKey, xml1, xml2);

								compareAndReport(map1, map2, xpSet1, xpSet2, heading,UniqueKey);

							} else {
								oldExtraXmls.add(xml1);
							}
						}else {
							oldExtraXmls.add(xml1);
						}
//}
					}); //end of forEach
				} catch (Exception e) {
					e.printStackTrace();
				}
			}).get(); // Wait for the task to complete
		} catch (Exception e) {
			e.printStackTrace();
		} finally {
			customThreadPool.shutdown();
		}
		System.out.println("\nOld XMLS Found : "+line1.get());



		removeExceptionalXmls();



		if(!oldExtraXmls.isEmpty()) {
			printBetweenDashedLine.accept(oldExtraXmlMsg, failureReportPath);

			for(String xml1:oldExtraXmls)
			{
				String UniqueKey = fetchUniqueKey(xml1);
				failureCount.incrementAndGet();
				mapFailures(failureOccurance, oldExtraXmlMsg,UniqueKey);
				printLine.accept("Unique Identifiers : " + UniqueKey, failureReportPath);
				printLine.accept("Old XML Body : " + xml1, failureReportPath);
				printLineBreak.accept(failureReportPath);
			}
		}



		printLine.accept("Comparison finished at : "+getTimestamp(),summaryPath);
		printLine.accept("Old xml's Found : "+line1.get(),summaryPath);
		printLine.accept("New Xml's Found : "+line2.get(),summaryPath);
		printFailCount.accept(failureCount.get(),summaryPath);
		printPassCount.accept(passCount.get(),summaryPath);
		printFailCount.accept(failureCount.get(),failureReportPath);
		printPassCount.accept(passCount.get(),successReportPath);
		printReportFooter.accept(failureReportPath);
		printReportFooter.accept(successReportPath);

		printFailureSummary.accept(failureOccurance,summaryPath);
		printReportFooter.accept(summaryPath);
		System.out.println("Comparison finished for "+fileName);

		return failureOccurance;

	}
	public Map<String, ConcurrentSkipListSet<String>> compare(String filePath1,
															  String filePath2,
															  String fileName,
															  String reportDirPath,
															  String propPath
						 )
	{


		failureReportPath=reportDirPath+fileName+failureReportPath;
		successReportPath=reportDirPath+fileName+successReportPath;
		summaryPath=reportDirPath+fileName+summaryPath;

        String DuplicateReportPath=reportDirPath+fileName+"_DuplicateXMLsReport";


        FileName=fileName;
        System.out.println(FileName);

        try {
            writeDuplicateLines(filePath1,DuplicateReportPath+"_Old.txt");
            writeDuplicateLines(filePath2,DuplicateReportPath+"_New.txt");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

        System.out.println("mpinTinXmaidMap size : "+mpinTinXmaidMap.size());

		String skipTags="", fullSkipTag,occSkipTag;
		AtomicReference<String> maxListUniqueTag= new AtomicReference<>("");
		int ThreadCount=2;

		AtomicInteger line2= new AtomicInteger(),
				line1= new AtomicInteger(),
				maxListSize= new AtomicInteger();
		Properties xmlProp = new Properties();
		try {
			FileInputStream inputStream = new FileInputStream(propPath);
			xmlProp.load(inputStream);
			skipTags=xmlProp.getProperty("ValueSkipTags");
			fullSkipTag=xmlProp.getProperty("FullSkipTags");
            occSkipTag=xmlProp.getProperty("OccuranceSkipTags");
			if(fileName.toLowerCase().contains("maintainorg"))
				fullSkipTag+=("|"+xmlProp.getProperty("MOFullSkipTags"));
			debugMode=xmlProp.getProperty("DebugMode").equalsIgnoreCase("yes");
            ignoreNewToOld=xmlProp.getProperty("SkipNewToOldCompare").equalsIgnoreCase("yes");
            ignoreOldToNew=xmlProp.getProperty("SkipOldToNewCompare").equalsIgnoreCase("yes");

			try {
				ThreadCount = Integer.parseInt(xmlProp.getProperty("ThreadCount"));
				if(ThreadCount<2)
					throw new NumberFormatException("Not a Valid Thread Count");
			}
			catch (NumberFormatException e) {
				ThreadCount=2;
			}
			initializeSkipTags.accept(skipTags);
			initializeFullSkipTags.accept(fullSkipTag);
            initializeOccuranceSkipTags.accept(occSkipTag);
		}


		catch (Exception e)
		{
			e.printStackTrace();
			printLine.accept("\nExeption Found:\n"+e,failureReportPath);
		}
		Map<String, List<String>> xmlKeyMap = new ConcurrentHashMap<>();
		ForkJoinPool customThreadPool = new ForkJoinPool(ThreadCount); // Adjust the parallelism level as needed


		printFailureReportHeading.accept(fileName,filePath1,filePath2,failureReportPath);//printing heading in  failure report
		printPassReportHeading.accept(fileName,filePath1,filePath2,successReportPath);//printing heading in  success report
		printSummaryHeading.accept(fileName,filePath1,filePath2,summaryPath);//printing heading in  success report


		try {
		    customThreadPool.submit(() -> {
		        try (Stream<String> lines = Files.lines(Paths.get(filePath2))) {
		            lines.parallel().filter(Objects::nonNull).forEach(xml2 -> {
					//if(xml2!=null) {
						line2.getAndIncrement();
						if (debugMode)
							System.out.println(line2.get());
						String UniqueKey = fetchUniqueKey(xml2);
						synchronized (xmlKeyMap.computeIfAbsent(UniqueKey, k -> new ArrayList<>())) {
							xmlKeyMap.get(UniqueKey).add(xml2);
							if(xmlKeyMap.get(UniqueKey).size() > maxListSize.get())
							{
								maxListSize.set(xmlKeyMap.get(UniqueKey).size());
								maxListUniqueTag.set(UniqueKey);
							}
						}
					//}
										});
									} catch (Exception e) {
		            e.printStackTrace();
					printLine.accept("\nException Found while reading from xml 2 #\n",failureReportPath);
					StackTraceElement[] st = e.getStackTrace();
					for(StackTraceElement s:st)
						printLine.accept(s.toString(),failureReportPath);

		        }
		    }).get(); // Wait for the task to complete
		} catch (Exception e) {
		    e.printStackTrace();
			printLine.accept("\nException Found while reading from xml 2 \n",failureReportPath);
			StackTraceElement[] st = e.getStackTrace();
			for(StackTraceElement s:st)
				printLine.accept(s.toString(),failureReportPath);
		}
		System.out.println("keys mapped for new xmls\nNew XMLS Found : "+line2.get());
		System.out.println("Largest List Size Received : "+maxListSize.get()+
				" for Unique Key : "+maxListUniqueTag.get());
		printLine.accept("Execution Mode : Parallel\nNumber of Threads Used : "+ThreadCount,summaryPath);
		printLine.accept("Comparison started at : "+getTimestamp(),summaryPath);


	try {
		customThreadPool.submit(() -> {
		try (  Stream<String> lines = Files.lines(Paths.get(filePath1)) )
		{

			lines.parallel().filter(Objects::nonNull).forEach(xml1 -> {
//if(xml1!=null) {
	line1.getAndIncrement();

	LinkedHashMap<String, Integer> map1 = new LinkedHashMap<>(); // old xml
	LinkedHashMap<String, Integer> map2 = new LinkedHashMap<>(); // new xml
	LinkedHashMap<String, Integer> xpSet1 = new LinkedHashMap<>();
	LinkedHashMap<String, Integer> xpSet2 = new LinkedHashMap<>();
	List<String> xml2List;

	Document document1 = createDocument.apply(xml1);
	if (document1 ==null)
	{
		handleDocCreationException(xml1,oldXmlType);
		return;
	}// Skip if document creation failed

	String UniqueKey = fetchUniqueKey(xml1), xml2 = "";
	if(xmlKeyMap.containsKey(UniqueKey)) {
		xml2List = xmlKeyMap.get(UniqueKey);
		if (UniqueKey.contains("=  |"))
			System.out.println("~"+fileName+" Missing Id XML : " + line1 + " | " + UniqueKey );
		if (debugMode) {
			int xmlLength = xml1.length();
			String xmlCategory;
			if (xmlLength > 100000 &&
					xmlLength <= 1000000)
				xmlCategory = "Average";
			else if (xmlLength > 1000000 &&
					xmlLength <= 10000000)
				xmlCategory = "Big";
			else if (xmlLength > 10000000 &&
					xmlLength <= 100000000)
				xmlCategory = "Huge";
			else if (xmlLength > 100000000)
				xmlCategory = "Very Huge";

			else
				xmlCategory = "Small";


				System.out.println("Processing XML : " + line1 + " | " + UniqueKey + " | xml size type " + xmlCategory + " | xml length " + xml1.length()
						+ " | list size  " + xml2List.size());
		}
		if (xml2List != null && !xml2List.isEmpty()) {
			Document document2;
			traverseAndAddValues(document1.getDocumentElement(), map1, xpSet1,UniqueKey);

			synchronized (xml2List) {
				if (xml2List.size() == 1) {
					xml2 = xml2List.get(0);
					document2 = createDocument.apply(xml2);
					if(document2==null)
					{
						handleDocCreationException(xml2,newXmlType);
						xml2List.remove(xml2);
						return;
					}

					traverseAndAddValues(document2.getDocumentElement(), map2, xpSet2,UniqueKey);

					xml2List.remove(xml2);
				} else
				{
					xml2 = getMostMatchedXml(xml1, map1, xml2List, map2, xpSet2);
					if(xml2.trim().isEmpty())
						return;
				}


			} //sync end

			String heading = getCompareHeading(UniqueKey, xml1, xml2);

			compareAndReport(map1, map2, xpSet1, xpSet2, heading,UniqueKey);

		} else {
			oldExtraXmls.add(xml1);
		}
	}else {
		oldExtraXmls.add(xml1);
	}
//}
			}); //end of forEach
		} catch (Exception e) {
			e.printStackTrace();
		}
			}).get(); // Wait for the task to complete
		} catch (Exception e) {
			e.printStackTrace();
		} finally {
			customThreadPool.shutdown();
		}
		System.out.println("\nOld XMLS Found : "+line1.get());

		for(Entry<String,List<String>> newXmls:xmlKeyMap.entrySet())
			if(!newXmls.getValue().isEmpty())
                newExtraXmls.addAll(newXmls.getValue());

		removeExceptionalXmls();

		if(!newExtraXmls.isEmpty() && !oldExtraXmls.isEmpty()) {

			Iterator<String> iterator = oldExtraXmls.iterator();
			while (iterator.hasNext()) {

				String xml1 = iterator.next();

				String uniqueTag1=fetchUniqueKey(xml1),uniqueTag2;
				if(exeptionIds.contains(uniqueTag1))
				{
					iterator.remove();
					continue;
				}

				LinkedHashMap<String, Integer> map1 = new LinkedHashMap<>(); // old xml
				LinkedHashMap<String, Integer> map2 = new LinkedHashMap<>(); // new xml
				LinkedHashMap<String, Integer> xpSet1 = new LinkedHashMap<>();
				LinkedHashMap<String, Integer> xpSet2 = new LinkedHashMap<>();

				Document document1 = createDocument.apply(xml1);
				if(document1==null)
				{
					handleDocCreationException(xml1,oldXmlType);
					continue;
				}
				traverseAndAddValues(document1.getDocumentElement(), map1, xpSet1,uniqueTag1);
				String	xml2 = getMostMatchedXml(xml1, map1, newExtraXmls, map2, xpSet2);
				uniqueTag2=fetchUniqueKey(xml2);
				if(exeptionIds.contains(uniqueTag2))
				{
					newExtraXmls.remove(xml2);
					continue;
				}

				if(xml2!=null && !xml2.trim().isEmpty())
				{
					String 	heading = getCompareHeadingForMissMatchKey(uniqueTag1,uniqueTag2, xml1, xml2);

					compareAndReport(map1, map2, xpSet1, xpSet2, heading,uniqueTag1);
					iterator.remove();
				}
			}

		}

		if(!oldExtraXmls.isEmpty()) {
			printBetweenDashedLine.accept(oldExtraXmlMsg, failureReportPath);

			for(String xml1:oldExtraXmls)
			{
				String UniqueKey = fetchUniqueKey(xml1);
				failureCount.incrementAndGet();
				mapFailures(failureOccurance, oldExtraXmlMsg,UniqueKey);
				printLine.accept("Unique Identifiers : " + UniqueKey, failureReportPath);
				printLine.accept("Old XML Body : " + xml1, failureReportPath);
				printLineBreak.accept(failureReportPath);
			}
		}
		if(!newExtraXmls.isEmpty()){
			printBetweenDashedLine.accept(newExtraXmlMsg,failureReportPath);

			for(String xml2:newExtraXmls) {
				String UniqueKey =fetchUniqueKey(xml2);

				failureCount.incrementAndGet();
				mapFailures(failureOccurance, newExtraXmlMsg,UniqueKey);
				printLine.accept("Unique Identifiers : " + UniqueKey, failureReportPath);
				printLine.accept("New XML Body : " + xml2, failureReportPath);
				printLineBreak.accept(failureReportPath);
			}
		}


		printLine.accept("Comparison finished at : "+getTimestamp(),summaryPath);
		printLine.accept("Old xml's Found : "+line1.get(),summaryPath);
		printLine.accept("New Xml's Found : "+line2.get(),summaryPath);
		printFailCount.accept(failureCount.get(),summaryPath);
		printPassCount.accept(passCount.get(),summaryPath);
		printFailCount.accept(failureCount.get(),failureReportPath);
		printPassCount.accept(passCount.get(),successReportPath);
		printReportFooter.accept(failureReportPath);
		printReportFooter.accept(successReportPath);

		printFailureSummary.accept(failureOccurance,summaryPath);
		printReportFooter.accept(summaryPath);
		System.out.println("Comparison finished for "+fileName);

		return failureOccurance;

	}

	private void removeExceptionalXmls()
	{
		Iterator<String> iterator1 = oldExtraXmls.iterator();
		Iterator<String> iterator2 = newExtraXmls.iterator();

		while (iterator1.hasNext()) {
			String xml = iterator1.next();
			String uniqueKey = fetchUniqueKey(xml);
			if (exeptionIds.contains(uniqueKey)) {
				iterator1.remove(); // Safely remove the XML from the list
			}
			}
		while (iterator2.hasNext()) {
			String xml = iterator2.next();
			String uniqueKey = fetchUniqueKey(xml);
			if (exeptionIds.contains(uniqueKey)) {
				iterator2.remove(); // Safely remove the XML from the list
			}
		}


	}

	private  String getMostMatchedXml(String oldXmlStr,
									  Map<String,Integer> oldXml
										,List<String> xmlList,
									  LinkedHashMap<String,Integer> map2,
									  LinkedHashMap<String,Integer> xpSet2)
	{
		String matchXml="";
		int length1 = oldXmlStr.length();


		int maxMatchCount=0, matchCount,minDifference=Integer.MAX_VALUE;
		for(String newXml:xmlList)
		{
			int length2 = newXml.length(),
					difference = Math.abs(length1 - length2);

			LinkedHashMap<String,Integer> map=new LinkedHashMap<>();//new xml
			LinkedHashMap<String,Integer> xpSet=new LinkedHashMap<>();
			Document document2 = createDocument.apply(newXml);
			if(document2==null)
			{
				handleDocCreationException(newXml,newXmlType);
				xmlList.remove(newXml);
				return "";
			}
			traverseAndAddValues(document2.getDocumentElement(), map, xpSet,fetchUniqueKey(newXml));
			matchCount=0;

			for(Entry<String,Integer> entry:oldXml.entrySet())
			{
				String node=entry.getKey();
				if(map.containsKey(node))
				{
					if(map.get(node).equals(entry.getValue()))
						matchCount++;
				}
			}
			for(Entry<String,Integer> entry:map.entrySet())
			{
				String node=entry.getKey();
				if(oldXml.containsKey(node))
				{
					if(oldXml.get(node).equals(entry.getValue()))
						matchCount++;
				}
			}
			//System.out.println(matchCount);
			if(matchCount>maxMatchCount)
			{
				maxMatchCount=matchCount;
				map2.clear();
				map2.putAll(map);
				xpSet2.clear();
				xpSet2.putAll(xpSet);
				matchXml=newXml;
				minDifference = difference;
			}
			else if(matchCount==maxMatchCount)
			{
				if(difference<minDifference)
				{
					minDifference=difference;
					map2.clear();
					map2.putAll(map);
					xpSet2.clear();
					xpSet2.putAll(xpSet);
					matchXml=newXml;
				}
			}

		}
		xmlList.remove(matchXml);
		return matchXml;

	}

	private static void mapKeyToList(Map<String,ConcurrentSkipListSet<String>> m,String key,String listItem)
	{
		m.computeIfAbsent(key, k -> new ConcurrentSkipListSet<>()).add(listItem);
	}
	private void mapFailures(Map<String,ConcurrentSkipListSet<String>> m,String key,String UniqueIds)
	{
		mapKeyToList(m,key,UniqueIds);
	}

	private void addInMapWithOccurence(Map<String, Integer> m, String objKey) {

        if(hasSkipOccuranceTag.test(objKey))
            m.put(objKey,1);
        else
    		m.merge(objKey, 1, Integer::sum);
	}

	private boolean isPracAddress(Node node)
	{
		if (node.getNodeType() == Node.TEXT_NODE) {
			Node tagNode = node.getParentNode();
			String value = node.getNodeValue().trim(),
					tag = tagNode.getNodeName();
			if (tag.equalsIgnoreCase("AddressUsageType")
					&& value.equals("1000001"))//<AddressUsageType>1000001</AddressUsageType>
				return true;
		}

		NodeList nodeList = node.getChildNodes();
		for (int i = 0; i < nodeList.getLength(); i++)
		{
			if(isPracAddress(nodeList.item(i)))
				return true;
		}
		return false;
	}

	private boolean isValidMaid(Node node,String UniqueKey)
	{
		if (node.getNodeType() == Node.TEXT_NODE) {
			Node tagNode = node.getParentNode();
			String value = node.getNodeValue().trim(),
					tag = tagNode.getNodeName();
			if (tag.equalsIgnoreCase("xmaid")
					&& hasMaid.test(UniqueKey,value))
				return true;
		}
		NodeList nodeList = node.getChildNodes();
		for (int i = 0; i < nodeList.getLength(); i++)
		{
			if(isValidMaid(nodeList.item(i),UniqueKey))
				return true;
		}
		return false;
	}

	private  void traverseAndAddValues(Node node,LinkedHashMap<String,Integer> m,LinkedHashMap<String,Integer> allXp,String UniqueKey) {

		if(FileName.toLowerCase().contains("maintainorg") &&
				node.getNodeName().equalsIgnoreCase("TCRMPartyAddressBObj")
				&& isValidMaid(node,UniqueKey))
			return;
		if (node.getNodeType() == Node.TEXT_NODE) {
			Node tagNode = node.getParentNode();
			String value = node.getNodeValue().trim(),
					tag = tagNode.getNodeName(),
					xpath = getXPath(tagNode);
			if (!value.isEmpty()) {
				if(skipTags.contains(tag) || skipTags.contains("*"))
					value="NA";
				if(FileName.toLowerCase().contains("maintainorg") && tag.equalsIgnoreCase("xmaid")
				&& hasMaid.test(UniqueKey,value))
					value="NA";
				XmlNode xmlObj = createXmlNode.apply(tag, value, removeIndexes.apply(xpath));
				String objKey = xmlObj.toString();
				addInMapWithOccurence(m, objKey);
			}
		} else
			addInMapWithOccurence(allXp, removeIndexes.apply(getXPath(node)));

		// Recursively traverse child nodes
		NodeList nodeList = node.getChildNodes();
		for (int i = 0; i < nodeList.getLength(); i++)
			traverseAndAddValues(nodeList.item(i),m,allXp,UniqueKey);
	}
	private  String getXPath(Node node) {
		if (node == null) {
			return null;
		}
		// If the node is the document node, return an empty string
		if (node.getNodeType() == Node.DOCUMENT_NODE) {
			return "";
		}
		// Get the parent node
		Node parent = node.getParentNode();

		// If the parent node is null, return the node name
		if (parent == null) {
			return "/" + node.getNodeName();
		}
		// Get the index of the node among its siblings with the same name
		int index = 1;
		for (Node sibling = node.getPreviousSibling(); sibling != null; sibling = sibling.getPreviousSibling()) {
			if (sibling.getNodeName().equals(node.getNodeName())) {
				index++;
			}
		}
		// Construct the XPath expression for the current node
		String nodeXPath = "/" + node.getNodeName();
		if (index > 1) {
			nodeXPath += "[" + index + "]";
		}
		// Recursively construct the XPath expression for the parent node
		return getXPath(parent) + nodeXPath;
	}
	public  List<Node> getAllSiblings(Node node) {
		List<Node> siblings = new ArrayList<>();
// Fetch previous siblings
		Node sibling = node.getPreviousSibling();
		while (sibling != null) {
			siblings.add(sibling);
			sibling = sibling.getPreviousSibling();
		}
// Fetch next siblings
		sibling = node.getNextSibling();
		while (sibling != null) {
			siblings.add(sibling);
			sibling = sibling.getNextSibling();
		}

		return siblings;
	}

	private String fetchUniqueKey(String xml) {
	    StringBuilder uniqueKey = new StringBuilder();
		if(FileName.toLowerCase().contains("consolidatedextract"))
		{
			uniqueKey.append("LTK = ").append(getTagValue(xml, "LTK")).append(" | ");
		}

		else {
			if (!FileName.toLowerCase().contains("hcp") && !FileName.toLowerCase().contains("tinowner")) //all exept to,hcp & hcpr
			{
				uniqueKey.append("MPIN = ").append(getTagValue(xml, "MPIN")).append(" | ");
				uniqueKey.append("TIN = ").append(getTagValue(xml, "TIN")).append(" | ");
			}
			if (FileName.toLowerCase().contains("hcp") &&
					!FileName.toLowerCase().contains("hcpr"))//hcp
			{
				uniqueKey.append("MPIN = ").append(getTagValue(xml, "HCP MPIN")).append(" | ");
			}

			if (FileName.toLowerCase().contains("multiaddresses") ||
					FileName.toLowerCase().contains("maintainorg")) //ma mo
			{
				uniqueKey.append("MAID = ").append(getTagValue(xml, "XMAID")).append(" | ");
			}
			if(FileName.toLowerCase().contains("taxentity") )
			{
				uniqueKey.append("MAID = ").append(getTagValue(xml, "ObjMAID")).append(" | ");
			}
			if(FileName.toLowerCase().contains("tinowner") )
			{
				uniqueKey.append("MPIN = ").append(getTagValue(xml, "MPIN")).append(" | ");
			}

			if (FileName.toLowerCase().contains("hcpr")) {
				uniqueKey.append("HCO MPIN = ").append(getTagValue(xml, "HCO MPIN HCPR")).append(" | ");
				uniqueKey.append("HCP MPIN = ").append(getTagValue(xml, "HCP MPIN HCPR")).append(" | ");
				uniqueKey.append("TIN = ").append(getTagValue(xml, "HCO TIN")).append(" | ");

				uniqueKey.append("AddressLineOne = ").append(getTagValue(xml, "AddressLineOne")).append(" | ");
				uniqueKey.append("City = ").append(getTagValue(xml, "City")).append(" | ");
				uniqueKey.append("ZipPostalCode = ").append(getTagValue(xml, "ZipPostalCode")).append(" | ");
				uniqueKey.append("ProvinceStateType = ").append(getTagValue(xml, "ProvinceStateType")).append(" | ");
				uniqueKey.append("CountryType = ").append(getTagValue(xml, "CountryType")).append(" | ");
			}
		}

	    return uniqueKey.toString();
	}

	private void handleDocCreationException(String xml,String xmlType)
	{
        String docCreateExceptionMessage = "Error in creating document from xml due to unsupported format in ";
        System.out.println(docCreateExceptionMessage +xmlType+"\nXML : "+xml);
		String UniqueKey = fetchUniqueKey(xml);
		mapFailures(failureOccurance, docCreateExceptionMessage +xmlType, UniqueKey);
		exeptionIds.add(UniqueKey);
		printLine.accept(docCreateExceptionMessage +xmlType+"\n"+UniqueKey+"\nXML : "+xml,failureReportPath);
	}
/*
	private  String getUniqueTagValues(Node node){
		String uniqueTag="",mpin=getMpin(node),tin=getTin(node),reqId=getRequestId(node);
		if(!reqId.equals("No Unique Tag Found"))
			uniqueTag+=("Request Id : "+reqId+" | ");
		if(!mpin.equals("No Unique Tag Found"))
			uniqueTag+=("MPIN = "+mpin+" | ");
		if(!tin.equals("No Unique Tag Found"))
			uniqueTag+=("TIN = "+tin+" | ");
		return uniqueTag;
	}
	private  String getUniqueTagHeaderHcpr(String AddressLineOne,String City,String ZipPostalCode,
										   String ProvinceStateType,String CountryType)
	{
		String uniqueTag="";
		if(tagHasContent.test(AddressLineOne))
			uniqueTag+=("AddressLineOne : "+AddressLineOne+" | ");
		if(tagHasContent.test(City))
			uniqueTag+=("City : "+City+" | ");
		if(tagHasContent.test(ZipPostalCode))
			uniqueTag+=("ZipPostalCode : "+ZipPostalCode+" | ");
		if(tagHasContent.test(ProvinceStateType))
			uniqueTag+=("ProvinceStateType : "+ProvinceStateType+" | ");
		if(tagHasContent.test(CountryType))
			uniqueTag+=("CountryType : "+CountryType+" | ");
		return uniqueTag;
	}
	private  String getUniqueTagHeader(String mpin,String tin,String reqId){
		String uniqueTag="";
		if(tagHasContent.test(reqId))
			uniqueTag+=("Request Id : "+reqId+" | ");
		if(tagHasContent.test(mpin))
			uniqueTag+=("MPIN : "+mpin+" | ");
		if(tagHasContent.test(tin))
			uniqueTag+=("TIN : "+tin+" | ");
		return uniqueTag;
	}

	private  String getRequestId(Node node) {
		if (node.getNodeType() == Node.TEXT_NODE)
		{
			Node tagNode = node.getParentNode();
			String value = node.getNodeValue().trim(),
					tag=tagNode.getNodeName();
			if(tag.equals("requestID"))
				return value;
		}

		// Recursively traverse child nodes
		NodeList nodeList = node.getChildNodes();
		String uniqueTag="No Unique Tag Found";
		for (int i = 0; i < nodeList.getLength(); i++)
		{
			uniqueTag=getRequestId(nodeList.item(i));
			if(tagHasContent.test(uniqueTag))
				return uniqueTag;
		}
		return uniqueTag;
	}

	private  String getTin(Node node) {
		if (node.getNodeType() == Node.TEXT_NODE)
		{
			Node tagNode = node.getParentNode();
			String value = node.getNodeValue().trim(),
					tag=tagNode.getNodeName();


			if ("IdentificationType".equals(tag) &&
					("1000010".equals(value)||"1000009".equals(value)||
							"1".equals(value)||"6".equals(value))) {
				List<Node> sibling = getAllSiblings(tagNode);

				for (Node s : sibling)
					if (s.getNodeType() == Node.ELEMENT_NODE && "IdentificationNumber".equals(s.getNodeName()))
						return s.getTextContent().trim();

			}
		}

		// Recursively traverse child nodes
		NodeList nodeList = node.getChildNodes();
		String uniqueTag="No Unique Tag Found";
		for (int i = 0; i < nodeList.getLength(); i++)
		{
			uniqueTag=getTin(nodeList.item(i));
			if(tagHasContent.test(uniqueTag))
				return uniqueTag;
		}
		return uniqueTag;
	}

	private  String getMpin(Node node) {
		if (node.getNodeType() == Node.TEXT_NODE)
		{
			Node tagNode = node.getParentNode();
			String value = node.getNodeValue().trim(),
					tag=tagNode.getNodeName();
			if ("AdminSystemType".equals(tag) && "1000000".equals(value)) {
				List<Node> sibling = getAllSiblings(tagNode);
				for (Node s : sibling)
					if (s.getNodeType() == Node.ELEMENT_NODE && "AdminPartyId".equals(s.getNodeName()))
						return s.getTextContent().trim();
			}
		}

		// Recursively traverse child nodes
		NodeList nodeList = node.getChildNodes();
		String uniqueTag="No Unique Tag Found";
		for (int i = 0; i < nodeList.getLength(); i++)
		{
			uniqueTag=getMpin(nodeList.item(i));
			if(tagHasContent.test(uniqueTag))
				return uniqueTag;
		}
		return uniqueTag;
	}

	private  HashMap<String,String> getAddressObj(Node node) {
		HashMap<String,String> addressObj=new HashMap<>();
		if (node.getNodeType() == Node.TEXT_NODE)
		{
			Node tagNode = node.getParentNode();
			String tag=tagNode.getNodeName();
			if(tag.equals("AddressLineOne")) {
				String value = node.getNodeValue().trim();
				addressObj.put("AddressLineOne",value);
				List<Node> sibling = getAllSiblings(tagNode);
				for (Node s : sibling) {
					if (s.getNodeType() == Node.ELEMENT_NODE && "City".equals(s.getNodeName()))
						addressObj.put("City", s.getTextContent().trim());
					if (s.getNodeType() == Node.ELEMENT_NODE && "ZipPostalCode".equals(s.getNodeName()))
						addressObj.put("ZipPostalCode", s.getTextContent().trim());
					if (s.getNodeType() == Node.ELEMENT_NODE && "ProvinceStateType".equals(s.getNodeName()))
						addressObj.put("ProvinceStateType", s.getTextContent().trim());
					if (s.getNodeType() == Node.ELEMENT_NODE && "CountryType".equals(s.getNodeName()))
						addressObj.put("CountryType", s.getTextContent().trim());
				}
				return addressObj;
			}
		}

		// Recursively traverse child nodes
		NodeList nodeList = node.getChildNodes();

		for (int i = 0; i < nodeList.getLength(); i++)
		{
			HashMap<String, String> addrMap = getAddressObj(nodeList.item(i));
			if(addrMap.containsKey("AddressLineOne") && addrMap.containsKey("City") &&
					addrMap.containsKey("ZipPostalCode") && addrMap.containsKey("ProvinceStateType") &&
					addrMap.containsKey("CountryType"))
				return addrMap;
		}
		return addressObj;
	}
	*/

}
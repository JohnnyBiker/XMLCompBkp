package xmlCompare;

import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class FileLogReportHandler {

	public static void moveFile(String sourcePath, String targetPath) {
		Path source = Paths.get(sourcePath);
		Path target = Paths.get(targetPath);

		try {
			// Ensure the target directory exists
			File targetDir = new File(target.getParent().toString());
			if (!targetDir.exists()) {
				targetDir.mkdirs();
			}

			// Move the file
			Files.move(source, target);
			System.out.println("File moved successfully from " + sourcePath + " to " + targetPath);
		} catch (IOException e) {
			System.err.println("Failed to move file: " + e.getMessage());
			e.printStackTrace();
		}
	}

	public static String getFirstLine(String filePath) {
		try (BufferedReader br = new BufferedReader(new FileReader(filePath))) {
			String line = br.readLine();
			if(!line.trim().isEmpty())
				return line; // Read and return the first line
		} catch (IOException e) {
			e.printStackTrace();
			return null; // Return null if an exception occurs
		}
		return "";
	}


	public synchronized static void writeReport(String path,String content,boolean append) {
		if(append)	
			content="\n"+content;
		try {
			FileWriter fw=new FileWriter(path, append);
			fw.append(content);
			fw.close();
				
		} catch (IOException e) {
			e.printStackTrace();
		}

	}
	public static void clearReport(String path) {

		try {
			FileWriter fw=new FileWriter(path, false);
			fw.append("");
			fw.close();
				
		} catch (IOException e) {
			e.printStackTrace();
		}

	}

	public static void createFolder(String folderPath) {
		File folder = new File(folderPath);

		if (!folder.exists()) {
			if (folder.mkdirs()) {
				System.out.println("Folder created successfully: " + folderPath);
			} else {
				System.out.println("Failed to create folder: " + folderPath);
			}
		} else {
			System.out.println("Folder already exists: " + folderPath);
		}
	}

	public static String getFileTimestamp() {
		SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMdd_HHmmss");
		return sdf.format(new Date());
	}
	public static String getTimestamp() {
		SimpleDateFormat sdf = new SimpleDateFormat("yyyy/MM/dd HH:mm:ss:SSS");
		return sdf.format(new Date());
	}


	public static String getRelevantFileName(String fileName)
	{
		fileName=fileName.split("\\.")[0];
		String releavantFileName="";
		for(int i=0;i<fileName.length();i++)
			if(Character.isAlphabetic(fileName.charAt(i)))
				releavantFileName+=fileName.charAt(i);
		return releavantFileName;
	}


	public static List<String> getAllFileNames(String directoryPath) {
	    List<String> fileNames = new ArrayList<>();
	    File directory = new File(directoryPath);

	    if (directory.exists() && directory.isDirectory()) {
	        traverseDirectory(directory, fileNames);
	        // keep only .xml files
	        fileNames.removeIf(name -> !name.toLowerCase().endsWith(".xml"));
	    }

	    return fileNames;
	}

	public static List<String> getAllSubdirectories(String directoryPath) {
		List<String> subdirectories = new ArrayList<>();
		File directory = new File(directoryPath);

		if (directory.exists() && directory.isDirectory()) {
			File[] files = directory.listFiles();

			if (files != null) {
				for (File file : files) {
					if (file.isDirectory()) {
						subdirectories.add(file.getAbsolutePath());
						subdirectories.addAll(getAllSubdirectories(file.getAbsolutePath()));
					}
				}
			}
		} else {
			System.out.println("Directory does not exist: " + directoryPath);
		}

		return subdirectories;
	}

	public static List<String> getAllSubdirectoryNames(String directoryPath) {
		List<String> subdirectoryNames = new ArrayList<>();
		File directory = new File(directoryPath);

		if (directory.exists() && directory.isDirectory()) {
			File[] files = directory.listFiles();

			if (files != null) {
				for (File file : files) {
					if (file.isDirectory()) {
						subdirectoryNames.add(file.getName());
						subdirectoryNames.addAll(getAllSubdirectoryNames(file.getAbsolutePath()));
					}
				}
			}
		} else {
			System.out.println("Directory does not exist: " + directoryPath);
		}

		return subdirectoryNames;
	}

	private static void traverseDirectory(File directory, List<String> fileNames) {
		File[] files = directory.listFiles();

		if (files != null) {
			for (File file : files) {
				if (file.isFile()) {
					fileNames.add(file.getName());
				} else if (file.isDirectory()) {
					traverseDirectory(file, fileNames);
				}
			}
		}
	}

	public static void copyDirectory(String sourceDir, String targetDir) {
		File sourceFolder = new File(sourceDir);
		File targetFolder = new File(targetDir);

		if (!sourceFolder.exists()) {
			System.out.println("Source directory does not exist.");
			return;
		}

		if (!targetFolder.exists()) {
			targetFolder.mkdirs();
		}

		File[] files = sourceFolder.listFiles();
		if (files != null) {
			for (File file : files) {
				Path sourcePath = Paths.get(file.getAbsolutePath());
				Path targetPath = Paths.get(targetFolder.getAbsolutePath(), file.getName());

				try {
					Files.copy(sourcePath, targetPath);
					System.out.println("Copied: " + file.getName());
				} catch (IOException e) {
					System.out.println("Failed to copy: " + file.getName());
					e.printStackTrace();
				}
			}
		}
	}

	public static void clearDirectory(String directoryPath) {
		File directory = new File(directoryPath);
		System.out.println("Clearing Directory :"+directoryPath);
		if (directory.exists() && directory.isDirectory()) {
			File[] files = directory.listFiles();

			if (files != null) {
				for (File file : files) {

					if (file.isFile()) {
						System.out.println( "Deleting file :"+file.getName());
						if(file.delete())
							System.out.println("File Deleted Successfully");
					} else if (file.isDirectory()) {
						System.out.println( "Deleting files in folder:"+file.getName());
						clearDirectory(file.getAbsolutePath());
						if(file.delete())
							System.out.println("File Deleted Successfully");;
					}
				}
			}
		}
	}

	/*
	public static void main(String[] args) {
		String filePath = "C:\\Users\\dmukopad\\IdeaProjects\\RhelXmlCompare2.0\\input\\newXmls\\";


		 traverseAndSplitFiles(filePath,filePath+"\\SplitInputXmls\\" );


	}

	public static void main(String[] args) {
		String filePath = "C:\\Users\\dmukopad\\IdeaProjects\\RhelXmlCompare2.0\\input\\newXmls\\NDB_HCPR_HealthCareProfessionalRole_20250324-230001.xml";
		String mpin = "7841570",tin="341475943",reqId="7841570";
		System.out.println("Searching start: ");
		String result = grepLineFromFile(filePath, mpin,tin,reqId);

		if (result != null) {
			System.out.println("Found line: " + result);
		}
		else {
			System.out.println("Search term not found in file.");
		}
	}

	public static void xxmain(String[] args) {
		String filePath = "C:\\TestXml\\inputXmls\\new\\NDB_HCPR_HealthCareProfessionalRole_20250324-230001.xml";
		String mpin = "7841570",tin="341475943",reqId="7841570";
		List<String> result = grepLinesFromFile(filePath, mpin,tin,reqId);

		if (result != null && !result.isEmpty()) {
			result.forEach(System.out::println);
		} else {
			System.out.println("Search term not found in file.");
		}
	}


	public static void xmain(String[] args) {
		String filePath = "C:\\TestXml\\inputXmls\\new\\NDB_HCPR_HealthCareProfessionalRole_20250324-230001.xml";


		try (Stream<String> lines = Files.lines(Paths.get(filePath))) {
			lines.forEach(System.out::println);
		} catch (IOException e) {
			e.printStackTrace();
		}
	}



	public static void splitFileByLine(String inputFilePath, String outputDir,String fileName) {
		File inputFile = new File(inputFilePath);

		try (BufferedReader br = new BufferedReader(new FileReader(inputFile))) {
			String line;
			int lineNumber = 0, fileNumber = 1;
			File newFile = null;
			BufferedWriter bw = null;

			while ((line = br.readLine()) != null) {
				if (lineNumber == 10000) {
					if (bw != null) {
						bw.close();
					}
					System.out.println("Created: " + newFile.getAbsolutePath());
					lineNumber = 0;
					fileNumber++;
				}
				if (lineNumber == 0) {
					newFile = new File(outputDir + fileName + fileNumber + ".xml");
					bw = new BufferedWriter(new FileWriter(newFile));
				}
				bw.write(line);
				bw.newLine();
				lineNumber++;
			}
			if (bw != null) {
				bw.close();
			}
		} catch (IOException e) {
			e.printStackTrace();
		}
	}

	public static void traverseAndSplitFiles(String directoryPath, String outputDir) {
		File directory = new File(directoryPath);

		if (directory.exists() && directory.isDirectory()) {
			File[] files = directory.listFiles();

			if (files != null) {
				for (File file : files) {
					if (file.isFile()) {
						String fileName = file.getName();
						String newDir=outputDir+getRelevantFileName(fileName)+"_SplitInputXmls\\";
						createFolder(newDir);
						FileLogReportHandler.splitFileByLine(file.getAbsolutePath(), newDir, getRelevantFileName(fileName));
						if(file.delete())
							System.out.println("File Deleted Successfully :"+fileName);
					}
				}
			}
		} else {
			System.out.println("Directory does not exist: " + directoryPath);
		}
	}
*/

}

package xmlCompare;


public class XmlNode {
	public String tagName="",
					tagValue="",
					xpath="";

	public static String seperator="~NonIndexedAbsoluteXpath~";

	public XmlNode(String tagName,String tagValue,String xpath)
	{
		this.tagName=tagName;
		this.tagValue=tagValue;
		this.xpath=xpath;
	}
	@Override
	public String toString() {
		return "Tag Name : "+ tagName+
				"\nTag Value : "+ tagValue+
				"\nXpath "+seperator+" "+ xpath;
	}
	@Override
	public boolean equals(Object obj) {
		XmlNode n=(XmlNode) obj;
		System.out.println("using obj type");
		if(this.tagName.equals(n.tagName) &&
				this.tagValue.equals(n.tagValue)&&
				this.xpath.equals(n.xpath))
					return true;
				return false;
	}

	

}

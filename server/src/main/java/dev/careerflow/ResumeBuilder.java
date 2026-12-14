package dev.careerflow;

import java.io.*;
import jakarta.validation.constraints.*;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.*;

final class ResumeBuilder implements AutoCloseable {
 record Draft(@NotBlank @Size(max=80) String collection,@NotBlank @Size(max=120) String label,
   @NotBlank @Size(max=100) String name,@NotBlank @Size(max=200) String contact,
   @Size(max=1500) String summary,@Size(max=1000) String skills,@Size(max=5000) String experience,
   @Size(max=2500) String education,@Size(max=4000) String projects){}
 private final PDDocument doc=new PDDocument();
 private final PDFont bold=new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
 private final PDFont regular=new PDType1Font(Standard14Fonts.FontName.HELVETICA);
 private PDPageContentStream out;
 private float y;
 private void page()throws IOException{
  if(out!=null)out.close();
  PDPage page=new PDPage(PDRectangle.A4);
  doc.addPage(page);
  out=new PDPageContentStream(doc,page);
  y=782;
 }
 private void line(String value,PDFont font,int size)throws IOException{
  if(y<55)page();
  out.beginText();
  out.setFont(font,size);
  if(font==bold)out.setNonStrokingColor(0.02f,0.33f,0.27f);
  else out.setNonStrokingColor(0.1f,0.16f,0.22f);
  out.newLineAtOffset(50,y);
  out.showText(value);
  out.endText();
  y-=size+5;
 }
 private void block(String text,PDFont font,int size)throws IOException{
  for(String paragraph:text.strip().split("\\R")){
   String current="";
   for(String word:paragraph.strip().split("\\s+")){
    String next=current.isEmpty()?word:current+" "+word;
    if(font.getStringWidth(next)*size/1000>490){
     if(!current.isEmpty())line(current,font,size);
     current="";
     for(char c:word.toCharArray()){
      if(font.getStringWidth(current+c)*size/1000>490){line(current,font,size);current="";}
      current+=c;
     }
    }else current=next;
   }
   line(current,font,size);
  }
 }
 private void section(String title,String text)throws IOException{
  if(text==null||text.isBlank())return;
  y-=16;
  if(y<85)page();
  line(title,bold,13);
  block(text,regular,11);
 }
 static byte[] build(Draft draft){
  try(var b=new ResumeBuilder()){
   b.page();
   b.block(draft.name,b.bold,24);
   b.block(draft.contact,b.regular,11);
   b.section("PROFILE",draft.summary);
   b.section("SKILLS",draft.skills);
   b.section("EXPERIENCE",draft.experience);
   b.section("PROJECTS",draft.projects);
   b.section("EDUCATION",draft.education);
   b.out.close();b.out=null;
   var bytes=new ByteArrayOutputStream();
   b.doc.save(bytes);
   return bytes.toByteArray();
  }catch(IOException|IllegalArgumentException e){throw ResumePdf.invalid();}
 }
 public void close()throws IOException{
  try{if(out!=null)out.close();}finally{doc.close();}
 }
}

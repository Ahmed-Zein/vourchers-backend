package com.custiva.hub.onboarding.web;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import com.custiva.hub.onboarding.domain.Contract;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

/** Printable local agreement, including the recorded signature when present. */
final class AgreementPdf {

	static byte[] render(Contract c) throws IOException {
		var lines = new ArrayList<String>();
		var text = c.text();
		lines.add("Custiva     /     Seller agreement     /     " + c.agreementVersion());
		lines.add(text.agreement());
		lines.add("Refund annex     /     " + text.refundVersion());
		lines.add(text.refundAnnex());
		lines.add("Offers and promotions     /     " + text.offersVersion());
		lines.add(text.offersAnnex());
		if (c.discount() != null) {
			var rate = c.discount().percentage();
			lines.add("Discount     /     " + c.discount().optionCode() + (rate == null ? "" : "   " + rate + "%"));
		}
		if (c.receipt() == null) {
			lines.add("Name and signature in blue ink     ___________________________________");
		}
		else {
			lines.add("Signed by " + c.receipt().signer());
			lines.add("Signed at " + c.receipt().signedAt());
			lines.add("Reference " + c.receipt().reference());
		}
		try (var pdf = new PDDocument(); var out = new ByteArrayOutputStream()) {
			File file = new File(System.getProperty("custiva.pdf.font", "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"));
			PDFont font = file.isFile() ? PDType0Font.load(pdf, file)
					: new PDType1Font(Standard14Fonts.FontName.HELVETICA);
			var wrapped = new ArrayList<String>();
			for (String paragraph : lines) {
				String line = "";
				for (String word : paragraph.split("\\s+")) {
					if (font.getStringWidth(line + word) > 42000) {
						wrapped.add(line);
						line = "";
					}
					line += word + " ";
				}
				wrapped.add(line);
				wrapped.add("");
			}
			for (List<String> chunk : wrapped.stream().gather(java.util.stream.Gatherers.windowFixed(37)).toList()) {
				var page = new PDPage(PDRectangle.A4);
				pdf.addPage(page);
				try (var stream = new PDPageContentStream(pdf, page)) {
					stream.beginText();
					stream.setFont(font, 11);
					stream.setLeading(19);
					stream.newLineAtOffset(54, 780);
					for (String line : chunk) {
						stream.showText(line);
						stream.newLine();
					}
					stream.endText();
				}
			}
			pdf.save(out);
			return out.toByteArray();
		}
	}

}
